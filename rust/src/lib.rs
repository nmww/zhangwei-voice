//! JNI bridge: exposes TinyASR (on-device speech recognition) to the 张维语音 Android app.
//!
//! The host (Android/Kotlin) unzips model files to disk and passes paths here; this crate
//! loads them with the streaming `load_file` API, runs live sessions, and returns results as
//! JSON strings (same event shape as TinyASR's own C API).

use jni::objects::{JClass, JFloatArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring};
use jni::JNIEnv;
use std::ptr;
use tinyasr::lid;
use tinyasr::{Event, Models, Options, Session, Word};

/// One loaded engine: several recognizer models (one per language pack) plus an optional
/// spoken-language-id model (tinylid).
pub struct Engine {
    models: Vec<Models>,
    lid: Option<lid::Model>,
}

// ---------------------------------------------------------------------------
// JSON output (identical shape to TinyASR's C API `events_json`)
// ---------------------------------------------------------------------------

fn esc(s: &str, out: &mut String) {
    out.push('"');
    for c in s.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            c if (c as u32) < 0x20 => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
}

fn words_json(ws: &[Word], out: &mut String) {
    out.push('[');
    for (i, w) in ws.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        out.push_str("{\"text\":");
        esc(&w.text, out);
        out.push_str(&format!(",\"start\":{:.2},\"end\":{:.2}", w.start, w.end));
        if w.join {
            out.push_str(",\"join\":true");
        }
        out.push('}');
    }
    out.push(']');
}

fn events_json(ev: &[Event]) -> String {
    let mut out = String::from("[");
    for (i, e) in ev.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        match e {
            Event::Commit(w) => {
                out.push_str("{\"type\":\"commit\",\"words\":");
                words_json(w, &mut out);
                out.push('}');
            }
            Event::Replace(w) => {
                out.push_str("{\"type\":\"replace\",\"words\":");
                words_json(w, &mut out);
                out.push('}');
            }
            Event::Partial { open, tail } => {
                out.push_str("{\"type\":\"partial\",\"open\":");
                words_json(open, &mut out);
                out.push_str(",\"tail\":");
                words_json(tail, &mut out);
                out.push('}');
            }
            Event::Eou { at, p } => {
                out.push_str(&format!("{{\"type\":\"eou\",\"at\":{:.2},\"p\":{:.3}}}", at, p));
            }
        }
    }
    out.push(']');
    out
}

fn read_f32(env: &mut JNIEnv, array: jni::sys::jfloatArray) -> Vec<f32> {
    let arr = unsafe { JFloatArray::from_raw(array) };
    let len = env.get_array_length(&arr).unwrap_or(0) as usize;
    let mut buf = vec![0f32; len];
    if len > 0 {
        let _ = env.get_float_array_region(arr, 0, &mut buf);
    }
    buf
}

fn get_string(env: &mut JNIEnv, j: &JString) -> String {
    env.get_string(j).map(|s| s.into()).unwrap_or_default()
}

fn into_jstring(env: &mut JNIEnv, s: String) -> jstring {
    match env.new_string(s) {
        Ok(j) => j.into_raw(),
        Err(_) => ptr::null_mut(),
    }
}

// ---------------------------------------------------------------------------
// JNI entry points (package com.zhangwei.voice, class TinyAsrEngine)
// ---------------------------------------------------------------------------

#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeVersion(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    tinyasr::version() as jint
}

/// Load models from disk paths (already-uncompressed files).
/// `asr_paths`: comma-separated recognizer paths; `vad_path`: silero_vad.onnx;
/// `para_path`: tinypar.tpar (may be empty); `lid_path`: tinylid.bin (may be empty).
/// Returns an engine handle (opaque), or 0 on failure.
#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeLoad(
    mut env: JNIEnv,
    _class: JClass,
    asr_paths: JString,
    vad_path: JString,
    para_path: JString,
    lid_path: JString,
) -> jlong {
    let asr_paths = get_string(&mut env, &asr_paths);
    let vad_path = get_string(&mut env, &vad_path);
    let para_path = get_string(&mut env, &para_path);
    let lid_path = get_string(&mut env, &lid_path);

    let mut models = Vec::new();
    for p in asr_paths.split(',').map(str::trim).filter(|s| !s.is_empty()) {
        match Models::load_file(p, &vad_path) {
            Ok(m) => models.push(m),
            Err(_) => return 0,
        }
    }
    if models.is_empty() {
        return 0;
    }

    let para_bytes: Option<Vec<u8>> = if para_path.trim().is_empty() {
        None
    } else {
        std::fs::read(para_path.trim()).ok()
    };
    for m in models.iter_mut() {
        let _ = m.set_para(para_bytes.as_deref());
    }

    let mut lid = None;
    if !lid_path.trim().is_empty() {
        if let Ok(bytes) = std::fs::read(lid_path.trim()) {
            if let Ok(mut lm) = lid::Model::from_bytes(&bytes) {
                if let Ok(vad_bytes) = std::fs::read(&vad_path) {
                    let _ = lm.set_vad(&vad_bytes);
                }
                lid = Some(lm);
            }
        }
    }

    Box::into_raw(Box::new(Engine { models, lid })) as jlong
}

/// All languages across all loaded models, comma-separated (e.g. "zh,en,es,it,pt").
#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeLangs(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return ptr::null_mut();
    }
    let engine = unsafe { &*(handle as *const Engine) };
    let mut all: Vec<String> = Vec::new();
    for m in &engine.models {
        for l in m.langs() {
            all.push(l.to_string());
        }
    }
    into_jstring(&mut env, all.join(","))
}

/// Spoken-language identification over `samples`. Returns "lang|prob" or null.
#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeDetect(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    samples: jni::sys::jfloatArray,
) -> jstring {
    if handle == 0 {
        return ptr::null_mut();
    }
    let engine = unsafe { &*(handle as *const Engine) };
    let buf = read_f32(&mut env, samples);
    match engine.lid.as_ref() {
        Some(lm) => {
            let cands: Vec<&str> = engine
                .models
                .iter()
                .flat_map(|m| m.langs())
                .collect();
            match lm.detect(&buf, &cands) {
                Some((lang, p)) => into_jstring(&mut env, format!("{}|{:.3}", lang, p)),
                None => ptr::null_mut(),
            }
        }
        None => ptr::null_mut(),
    }
}

/// Start a live session in exactly one language. Returns a session handle, or 0.
#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeSessionNew(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    lang: JString,
    beam: jint,
    low_cpu: jboolean,
) -> jlong {
    if handle == 0 {
        return 0;
    }
    let engine = unsafe { &*(handle as *const Engine) };
    let lang = get_string(&mut env, &lang);

    for m in &engine.models {
        let has = m.langs().iter().any(|l| {
            l.eq_ignore_ascii_case(&lang)
                || l
                    .split(['-', '_'])
                    .next()
                    .map(|b| b.eq_ignore_ascii_case(&lang))
                    .unwrap_or(false)
        });
        if !has {
            continue;
        }
        // The model lives in the heap Box<Engine>; the session borrows it for its lifetime.
        let m: &'static Models = unsafe { &*(m as *const Models) };
        let mut opt = Options::default();
        if beam > 0 {
            opt.beam = beam as usize;
        }
        opt.low_cpu = low_cpu != 0;
        match Session::new(m, &lang, opt) {
            Ok(s) => return Box::into_raw(Box::new(s)) as jlong,
            Err(_) => return 0,
        }
    }
    0
}

#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeSessionPush(
    mut env: JNIEnv,
    _class: JClass,
    session: jlong,
    samples: jni::sys::jfloatArray,
) -> jstring {
    if session == 0 {
        return ptr::null_mut();
    }
    let s = unsafe { &mut *(session as *mut Session<'static>) };
    let buf = read_f32(&mut env, samples);
    let events = s.push(&buf);
    into_jstring(&mut env, events_json(&events))
}

#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeSessionFinish(
    mut env: JNIEnv,
    _class: JClass,
    session: jlong,
) -> jstring {
    if session == 0 {
        return ptr::null_mut();
    }
    let s = unsafe { &mut *(session as *mut Session<'static>) };
    let events = s.finish();
    into_jstring(&mut env, events_json(&events))
}

#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeSessionFree(
    _env: JNIEnv,
    _class: JClass,
    session: jlong,
) {
    if session != 0 {
        unsafe {
            drop(Box::from_raw(session as *mut Session<'static>));
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_zhangwei_voice_TinyAsrEngine_nativeFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut Engine));
        }
    }
}
