package com.example.enterprisedocumentstorageandsharingplatform.service;

public class FileVersionNotFoundException extends RuntimeException {
    public FileVersionNotFoundException(String message) {
        super(message);
    }
}
