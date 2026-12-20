//! Numeric-only map conversion and bounded startup JAR prefetch.
//! The JNI shim owns its buffers; no JVM reference or borrowed Java-heap memory
//! crosses a Rust worker boundary.

#![deny(unsafe_op_in_unsafe_fn)]

#[cfg(target_arch = "x86_64")]
use std::arch::x86_64::*;
use std::ffi::CStr;
use std::fs::File;
use std::hint::black_box;
use std::io::Read;
use std::path::PathBuf;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::{panic::catch_unwind, slice, thread};

const MAX_PIXELS: usize = 262_144;
const MIN_PIXELS_PER_LANE: usize = 4096;

#[derive(Clone, Copy)]
struct Rgb(i32, i32, i32);

impl From<u32> for Rgb {
    fn from(color: u32) -> Self {
        Self(
            ((color >> 16) & 255) as i32,
            ((color >> 8) & 255) as i32,
            (color & 255) as i32,
        )
    }
}

fn closest(pixel: u32, palette: &[Rgb]) -> u8 {
    if pixel >> 24 < 128 {
        return 0;
    }
    let Rgb(r, g, b) = pixel.into();
    let mut best = i32::MAX;
    let mut winner = 0;
    for (i, &Rgb(pr, pg, pb)) in palette.iter().enumerate() {
        let (dr, dg, db, sum) = (r - pr, g - pg, b - pb, r + pr);
        let distance = (1024 + sum) * dr * dr + 2048 * dg * dg + (1534 - sum) * db * db;
        if distance < best {
            best = distance;
            winner = (i + 4) as u8;
        }
    }
    winner
}

fn match_scalar(pixels: &[u32], output: &mut [u8], palette: &[Rgb]) {
    for (dst, &pixel) in output.iter_mut().zip(pixels) {
        *dst = closest(pixel, palette);
    }
}

#[cfg(target_arch = "x86_64")]
#[target_feature(enable = "avx2")]
unsafe fn match_avx2(pixels: &[u32], output: &mut [u8], palette: &[Rgb]) {
    let ff = _mm256_set1_epi32(255);
    let alpha_threshold = _mm256_set1_epi32(127);
    let zero = _mm256_setzero_si256();
    let (pixels, tail) = pixels.as_chunks::<8>();
    let (output, tail_out) = output.as_chunks_mut::<8>();
    for (pix, dst) in pixels.iter().zip(output) {
        // SAFETY: each input chunk has exactly eight 32-bit elements.
        let packed = unsafe { _mm256_loadu_si256(pix.as_ptr().cast()) };
        let opaque = _mm256_cmpgt_epi32(_mm256_srli_epi32::<24>(packed), alpha_threshold);
        if _mm256_movemask_epi8(opaque) == 0 {
            dst.fill(0);
            continue;
        }
        let r = _mm256_and_si256(_mm256_srli_epi32::<16>(packed), ff);
        let g = _mm256_and_si256(_mm256_srli_epi32::<8>(packed), ff);
        let b = _mm256_and_si256(packed, ff);
        let mut best = _mm256_set1_epi32(i32::MAX);
        let mut winner = zero;
        for (i, &Rgb(pr, pg, pb)) in palette.iter().enumerate() {
            let pr = _mm256_set1_epi32(pr);
            let sum = _mm256_add_epi32(r, pr);
            let dr = _mm256_sub_epi32(r, pr);
            let dg = _mm256_sub_epi32(g, _mm256_set1_epi32(pg));
            let db = _mm256_sub_epi32(b, _mm256_set1_epi32(pb));
            // Exactly 512 times the Java distance. With 8-bit channels the
            // result fits an i32. Strict comparison keeps the first tie.
            let red = _mm256_mullo_epi32(
                _mm256_mullo_epi32(dr, dr),
                _mm256_add_epi32(_mm256_set1_epi32(1024), sum),
            );
            let green = _mm256_slli_epi32::<11>(_mm256_mullo_epi32(dg, dg));
            let blue = _mm256_mullo_epi32(
                _mm256_mullo_epi32(db, db),
                _mm256_sub_epi32(_mm256_set1_epi32(1534), sum),
            );
            let distance = _mm256_add_epi32(_mm256_add_epi32(red, green), blue);
            let closer = _mm256_cmpgt_epi32(best, distance);
            best = _mm256_min_epi32(best, distance);
            winner = _mm256_blendv_epi8(winner, _mm256_set1_epi32(i as i32 + 4), closer);
        }
        let mut values = [0i32; 8];
        // SAFETY: values has space for all eight lanes and unaligned stores are supported.
        unsafe {
            _mm256_storeu_si256(values.as_mut_ptr().cast(), _mm256_and_si256(winner, opaque))
        };
        for (result, value) in dst.iter_mut().zip(values) {
            *result = value as u8;
        }
    }
    for (dst, &pixel) in tail_out.iter_mut().zip(tail) {
        *dst = closest(pixel, palette);
    }
}

fn match_pixels(pixels: &[u32], output: &mut [u8], palette: &[Rgb]) {
    #[cfg(target_arch = "x86_64")]
    if meldrite_map_has_avx2() != 0 {
        // SAFETY: AVX2 and OS support were checked immediately above.
        unsafe { match_avx2(pixels, output, palette) };
        return;
    }
    match_scalar(pixels, output, palette);
}

fn warmup_file(path: &PathBuf) -> bool {
    let Ok(mut file) = File::open(path) else {
        return false;
    };
    let mut buffer = vec![0u8; 1024 * 1024];
    loop {
        match file.read(&mut buffer) {
            Ok(0) => return true,
            Ok(size) => {
                black_box(&buffer[..size]);
            }
            Err(_) => return false,
        }
    }
}

fn warmup_paths(paths: Vec<PathBuf>, lanes: usize) -> u32 {
    if paths.is_empty() {
        return 0;
    }
    let lanes = lanes.clamp(1, 4).min(paths.len());
    let chunk = paths.len().div_ceil(lanes);
    let warmed = AtomicUsize::new(0);
    thread::scope(|scope| {
        let counter = &warmed;
        for group in paths.chunks(chunk).skip(1) {
            scope.spawn(move || {
                for path in group {
                    if warmup_file(path) {
                        counter.fetch_add(1, Ordering::Relaxed);
                    }
                }
            });
        }
        if let Some(group) = paths.chunks(chunk).next() {
            for path in group {
                if warmup_file(path) {
                    warmed.fetch_add(1, Ordering::Relaxed);
                }
            }
        }
    });
    warmed.load(Ordering::Relaxed) as u32
}

#[no_mangle]
pub extern "C" fn meldrite_map_abi() -> u32 {
    1
}

#[no_mangle]
pub extern "C" fn meldrite_map_available() -> i32 {
    1
}

#[no_mangle]
pub extern "C" fn meldrite_map_has_avx2() -> i32 {
    #[cfg(target_arch = "x86_64")]
    {
        is_x86_feature_detected!("avx2").into()
    }
    #[cfg(not(target_arch = "x86_64"))]
    {
        0
    }
}

/// Read the selected startup JARs into the OS page cache before JVM class loading.
/// The paths are copied before workers start and no C pointer escapes this call.
///
/// # Safety
/// `paths` must point to `count` valid NUL-terminated C strings for the duration
/// of this call.
#[no_mangle]
pub unsafe extern "C" fn meldrite_runtime_warmup(
    paths: *const *const std::ffi::c_char,
    count: usize,
    lanes: u32,
) -> u32 {
    if paths.is_null() || count == 0 || count > 4096 {
        return 0;
    }
    let result = catch_unwind(|| {
        // SAFETY: the JNI shim keeps all UTF-8 strings alive until this call returns.
        let raw = unsafe { slice::from_raw_parts(paths, count) };
        let owned = raw
            .iter()
            .filter_map(|pointer| {
                if pointer.is_null() {
                    return None;
                }
                // SAFETY: each pointer is a valid NUL-terminated UTF-8 JNI string.
                unsafe { CStr::from_ptr(*pointer) }
                    .to_str()
                    .ok()
                    .map(PathBuf::from)
            })
            .collect::<Vec<_>>();
        warmup_paths(owned, lanes as usize)
    });
    result.unwrap_or(0)
}

/// # Safety
/// Buffers must be valid, properly aligned and disjoint for the stated lengths.
#[no_mangle]
pub unsafe extern "C" fn meldrite_map_convert(
    pixels: *const u32,
    output: *mut u8,
    n: usize,
    palette: *const u32,
    colors: usize,
    lanes: u32,
) -> i32 {
    if !(1..=MAX_PIXELS).contains(&n)
        || !(4..=256).contains(&colors)
        || !(1..=4).contains(&lanes)
        || pixels.is_null()
        || output.is_null()
        || palette.is_null()
        || meldrite_map_available() == 0
    {
        return 0;
    }
    // SAFETY: the JNI shim supplies separate native buffers; no worker escapes this call.
    let pixels = unsafe { slice::from_raw_parts(pixels, n) };
    let output = unsafe { slice::from_raw_parts_mut(output, n) };
    let palette = unsafe { slice::from_raw_parts(palette, colors) };
    let mut rgb = [Rgb(0, 0, 0); 252];
    for (entry, &color) in rgb.iter_mut().zip(&palette[4..]) {
        *entry = color.into();
    }
    let palette = &rgb[..colors - 4];
    let lanes = (n / MIN_PIXELS_PER_LANE).clamp(1, lanes as usize);
    let convert = |input: &[u32], result: &mut [u8]| match_pixels(input, result, palette);
    // Do not unwind across C. A failed spawn or panic discards the whole output in the shim.
    let result = catch_unwind(std::panic::AssertUnwindSafe(|| {
        if lanes == 1 {
            convert(pixels, output);
            return Ok(());
        }
        let chunk = n.div_ceil(lanes * 8) * 8;
        thread::scope(|scope| -> std::io::Result<()> {
            let (first, rest) = pixels.split_at(chunk);
            let (first_output, rest_output) = output.split_at_mut(chunk);
            for (src, dst) in rest.chunks(chunk).zip(rest_output.chunks_mut(chunk)) {
                thread::Builder::new().spawn_scoped(scope, move || convert(src, dst))?;
            }
            convert(first, first_output);
            Ok(())
        })
    }));
    matches!(result, Ok(Ok(()))).into()
}
