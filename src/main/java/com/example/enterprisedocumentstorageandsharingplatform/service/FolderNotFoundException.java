package com.example.enterprisedocumentstorageandsharingplatform.service;

public class FolderNotFoundException extends RuntimeException {
    public FolderNotFoundException(String message) {
        super(message);
    }
}
