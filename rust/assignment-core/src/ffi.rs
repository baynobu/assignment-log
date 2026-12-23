use crate::ai_schema::{build_ai_prompt_json, validate_ai_response_json};
use crate::envelope::{encode_result, CoreError, ErrorCode};
use crate::html_to_md::convert_html_to_markdown_json;
use crate::quick_parser::parse_quick_input_json;
use crate::reminder_engine::compute_reminders_json;
use crate::week_engine::{compute_tasks_urgency_json, compute_week_plan_json};
use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn to_jstring(env: &JNIEnv<'_>, payload: String) -> jstring {
    match env.new_string(payload) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn dispatch_with_panic_guard(input: &str, handler: fn(&str) -> String) -> String {
    match catch_unwind(AssertUnwindSafe(|| handler(input))) {
        Ok(json) => json,
        Err(_) => encode_result::<()>(Err(CoreError::new(
            ErrorCode::InternalError,
            "Kesalahan internal Rust core",
        ))),
    }
}

fn handle_jni_json_call(
    mut env: JNIEnv<'_>,
    request_json: JString<'_>,
    handler: fn(&str) -> String,
) -> jstring {
    if request_json.is_null() {
        let err = encode_result::<()>(Err(CoreError::invalid_input("Input JSON bernilai null")));
        return to_jstring(&env, err);
    }

    let response = match env.get_string(&request_json) {
        Ok(java_str) => {
            let rust_str: String = java_str.into();
            dispatch_with_panic_guard(&rust_str, handler)
        }
        Err(_) => encode_result::<()>(Err(CoreError::invalid_input("Gagal membaca UTF-8 JString"))),
    };

    to_jstring(&env, response)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeComputeWeekPlan(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, compute_week_plan_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeComputeTasksUrgency(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, compute_tasks_urgency_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeParseQuickInput(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, parse_quick_input_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeComputeReminders(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, compute_reminders_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeConvertHtmlToMarkdown(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, convert_html_to_markdown_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeBuildAiPrompt(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, build_ai_prompt_json)
}

#[no_mangle]
pub extern "system" fn Java_io_github_baynobu_assignmentlog_core_RustCoreBridge_nativeValidateAiResponse(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    request_json: JString<'_>,
) -> jstring {
    handle_jni_json_call(env, request_json, validate_ai_response_json)
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::Value;

    fn panicking_handler(_input: &str) -> String {
        panic!("simulated ffi panic")
    }

    #[test]
    fn panic_guard_catches_panic_and_returns_internal_error_envelope() {
        let json = dispatch_with_panic_guard("{}", panicking_handler);
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("expected valid error envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(false));
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("code"))
                .and_then(Value::as_str),
            Some("INTERNAL_ERROR")
        );
    }

    #[test]
    fn panic_guard_dispatches_normal_week_plan_call() {
        let json = dispatch_with_panic_guard(
            r#"{"semesterStartIso":"2027-02-08","todayIso":"2027-02-10"}"#,
            compute_week_plan_json,
        );
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("expected valid ok envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(true));
        assert_eq!(
            parsed
                .get("data")
                .and_then(|d| d.get("currentWeek"))
                .and_then(Value::as_u64),
            Some(1)
        );
    }

    #[test]
    fn panic_guard_dispatches_html_to_markdown_call() {
        let json = dispatch_with_panic_guard(
            r#"{"html":"<main><h1>Modul 1</h1><p>Pengenalan Rust dan Android JNI dengan detail lengkap untuk mahasiswa semester enam.</p></main>","sourceUrl":"https://example.com/m1"}"#,
            convert_html_to_markdown_json,
        );
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("expected valid ok envelope json");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(true));
        assert_eq!(
            parsed
                .get("data")
                .and_then(|d| d.get("title"))
                .and_then(Value::as_str),
            Some("Modul 1")
        );
    }

    #[test]
    fn panic_guard_dispatches_ai_schema_calls() {
        let prompt_json = dispatch_with_panic_guard(
            r#"{"action":"BREAKDOWN_STEPS","taskContext":{"title":"Buat REST API Rust"}}"#,
            build_ai_prompt_json,
        );
        let Ok(prompt_parsed) = serde_json::from_str::<Value>(&prompt_json) else {
            panic!("expected valid ok envelope json");
        };
        assert_eq!(prompt_parsed.get("ok").and_then(Value::as_bool), Some(true));

        let val_json = dispatch_with_panic_guard(
            r#"{"action":"BREAKDOWN_STEPS","rawModelOutput":"```json\n{\"summary\":\"Ringkas\",\"steps\":[\"Siapkan endpoint\"]}\n```"}"#,
            validate_ai_response_json,
        );
        let Ok(val_parsed) = serde_json::from_str::<Value>(&val_json) else {
            panic!("expected valid ok envelope json");
        };
        assert_eq!(val_parsed.get("ok").and_then(Value::as_bool), Some(true));
    }
}
