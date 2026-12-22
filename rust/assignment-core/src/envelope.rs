#![forbid(unsafe_code)]

use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};
use std::fmt;

const FALLBACK_SERIALIZATION_ERROR: &str =
    "{\"ok\":false,\"error\":{\"code\":\"INTERNAL_ERROR\",\"message\":\"Gagal melakukan serialisasi respons JSON\"}}";

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ErrorCode {
    InvalidJson,
    InvalidInput,
    InvalidDate,
    OutOfRange,
    InternalError,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CoreError {
    pub code: ErrorCode,
    pub message: String,
}

impl CoreError {
    pub fn new(code: ErrorCode, message: impl Into<String>) -> Self {
        Self {
            code,
            message: message.into(),
        }
    }

    pub fn invalid_json(message: impl Into<String>) -> Self {
        Self::new(ErrorCode::InvalidJson, message)
    }

    pub fn invalid_input(message: impl Into<String>) -> Self {
        Self::new(ErrorCode::InvalidInput, message)
    }

    pub fn invalid_date(message: impl Into<String>) -> Self {
        Self::new(ErrorCode::InvalidDate, message)
    }

    pub fn out_of_range(message: impl Into<String>) -> Self {
        Self::new(ErrorCode::OutOfRange, message)
    }
}

impl fmt::Display for CoreError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{:?}: {}", self.code, self.message)
    }
}

impl std::error::Error for CoreError {}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ApiEnvelope<T> {
    pub ok: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub data: Option<T>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub error: Option<CoreError>,
}

impl<T> ApiEnvelope<T> {
    pub fn ok(data: T) -> Self {
        Self {
            ok: true,
            data: Some(data),
            error: None,
        }
    }

    pub fn err(error: CoreError) -> Self {
        Self {
            ok: false,
            data: None,
            error: Some(error),
        }
    }
}

pub fn decode_request<T: DeserializeOwned>(raw_json: &str) -> Result<T, CoreError> {
    serde_json::from_str(raw_json)
        .map_err(|err| CoreError::invalid_json(format!("Format JSON tidak valid: {err}")))
}

pub fn encode_result<T: Serialize>(result: Result<T, CoreError>) -> String {
    let envelope = match result {
        Ok(data) => ApiEnvelope::ok(data),
        Err(err) => ApiEnvelope::err(err),
    };
    serde_json::to_string(&envelope).unwrap_or_else(|_| FALLBACK_SERIALIZATION_ERROR.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::Value;

    #[derive(Debug, Serialize, Deserialize, PartialEq, Eq)]
    struct SamplePayload {
        value: i32,
    }

    #[test]
    fn encodes_ok_envelope_without_error_field() {
        let json = encode_result(Ok(SamplePayload { value: 42 }));
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("failed to parse ok envelope: {json}");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(true));
        assert_eq!(
            parsed
                .get("data")
                .and_then(|d| d.get("value"))
                .and_then(Value::as_i64),
            Some(42)
        );
        assert!(parsed.get("error").is_none());
    }

    #[test]
    fn encodes_error_envelope_without_data_field() {
        let json = encode_result::<SamplePayload>(Err(CoreError::invalid_input("Judul kosong")));
        let Ok(parsed) = serde_json::from_str::<Value>(&json) else {
            panic!("failed to parse error envelope: {json}");
        };
        assert_eq!(parsed.get("ok").and_then(Value::as_bool), Some(false));
        assert!(parsed.get("data").is_none());
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("code"))
                .and_then(Value::as_str),
            Some("INVALID_INPUT")
        );
        assert_eq!(
            parsed
                .get("error")
                .and_then(|e| e.get("message"))
                .and_then(Value::as_str),
            Some("Judul kosong")
        );
    }

    #[test]
    fn decode_request_maps_invalid_json_to_core_error() {
        let res = decode_request::<SamplePayload>("{not valid json");
        let Err(err) = res else {
            panic!("expected error for malformed JSON");
        };
        assert_eq!(err.code, ErrorCode::InvalidJson);
    }
}
