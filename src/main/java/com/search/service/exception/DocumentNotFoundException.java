package com.search.service.exception;

/**
 * Thrown when a document with the requested id/tenant combination does not exist
 * or has been soft-deleted.
 */
public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(String documentId) {
        super("Document not found: " + documentId);
    }
}
