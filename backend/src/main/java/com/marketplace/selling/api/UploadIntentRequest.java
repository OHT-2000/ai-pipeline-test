package com.marketplace.selling.api;

public record UploadIntentRequest(String fileName, String contentType, long byteSize) {
}
