package com.smartprint.model;

/**
 * Abstraction representing any document unit that can be validated and printed
 * through the SmartPrint spooler pipeline.
 */
public interface Printable {
    String getDocumentName();

    String getStoredFilePath();

    int getPageCount();

    int getCopies();

    String getPageRange();

    String getPaperSize();

    void validatePrintable();
}
