package org.myorganization.template.webapp.controller;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Builds the HTTP response of a CSV export: UTF-8 content and an attachment file name with the
 * export date ({@code <name>_yyyy-MM-dd.csv}).
 */
final class CsvResponse {

    private static final MediaType TEXT_CSV_UTF8 = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private CsvResponse() {
    }

    static ResponseEntity<byte[]> of(byte[] content, String baseName) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_CSV_UTF8);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(baseName + "_" + LocalDate.now(ZoneId.systemDefault()) + ".csv")
                .build());
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
