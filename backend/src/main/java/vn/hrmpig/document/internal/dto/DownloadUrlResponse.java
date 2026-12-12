package vn.hrmpig.document.internal.dto;

/** Short-lived download or preview target for a document. */
public record DownloadUrlResponse(
    String url, boolean presigned, boolean previewable, String contentType, String filename) {}
