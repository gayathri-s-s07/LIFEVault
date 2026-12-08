package com.lifevault.dto.document;

public record DocumentContent(String filename, String mimeType, byte[] bytes) {
}
