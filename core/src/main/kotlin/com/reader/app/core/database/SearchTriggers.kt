package com.reader.app.core.database

/**
 * SQLite triggers for keeping FTS virtual tables in sync with main tables.
 *
 * These triggers are created as part of the migration and automatically maintain
 * the full-text search index when the main tables are modified.
 *
 * Uses external content tables (content=) for efficiency - the FTS tables don't
 * store their own copy of the text, but instead reference the main tables.
 */
object SearchTriggers {

    /**
     * Creates all FTS triggers for BookEntity <-> BookSearchEntity synchronization.
     */
    const val CREATE_BOOK_FTS_TRIGGERS = """
        -- Trigger: Insert into books_fts when a book is inserted
        CREATE TRIGGER IF NOT EXISTS books_fts_insert AFTER INSERT ON books BEGIN
            INSERT INTO books_fts(rowid, title, author, description, genre, series, series_display_name, asset_id)
            VALUES (new.id, new.title, new.author, '', new.genre, new.seriesId, new.sequenceDisplayName, new.assetId);
        END;

        -- Trigger: Update books_fts when a book is updated
        CREATE TRIGGER IF NOT EXISTS books_fts_update AFTER UPDATE ON books BEGIN
            UPDATE books_fts
            SET title = new.title,
                author = new.author,
                description = '',
                genre = new.genre,
                series = new.seriesId,
                series_display_name = new.sequenceDisplayName,
                asset_id = new.assetId
            WHERE rowid = new.id;
        END;

        -- Trigger: Delete from books_fts when a book is deleted
        CREATE TRIGGER IF NOT EXISTS books_fts_delete AFTER DELETE ON books BEGIN
            DELETE FROM books_fts WHERE rowid = old.id;
        END;
    """

    /**
     * Creates all FTS triggers for AnnotationEntity <-> AnnotationSearchEntity synchronization.
     */
    const val CREATE_ANNOTATION_FTS_TRIGGERS = """
        -- Trigger: Insert into annotations_fts when an annotation is inserted
        CREATE TRIGGER IF NOT EXISTS annotations_fts_insert AFTER INSERT ON annotations BEGIN
            INSERT INTO annotations_fts(rowid, selected_text, note_text, book_id, chapter_index, cfi_start, cfi_end, annotation_id, type, color, created_date)
            VALUES (new.id, new.selectedText, new.noteText, new.assetId, new.chapterIndex, new.cfiStart, new.cfiEnd, new.annotationId, new.type, new.color, new.createdDate);
        END;

        -- Trigger: Update annotations_fts when an annotation is updated
        CREATE TRIGGER IF NOT EXISTS annotations_fts_update AFTER UPDATE ON annotations BEGIN
            UPDATE annotations_fts
            SET selected_text = new.selectedText,
                note_text = new.noteText,
                book_id = new.assetId,
                chapter_index = new.chapterIndex,
                cfi_start = new.cfiStart,
                cfi_end = new.cfiEnd,
                annotation_id = new.annotationId,
                type = new.type,
                color = new.color,
                created_date = new.createdDate
            WHERE rowid = new.id;
        END;

        -- Trigger: Delete from annotations_fts when an annotation is deleted
        CREATE TRIGGER IF NOT EXISTS annotations_fts_delete AFTER DELETE ON annotations BEGIN
            DELETE FROM annotations_fts WHERE rowid = old.id;
        END;
    """

    /**
     * Creates all FTS4 external-content sync triggers for PdfPageEntity <-> PdfPageSearchEntity.
     * Matches Room's generated triggers for `pdf_pages_fts` (which indexes only `text`).
     */
    const val CREATE_PDF_PAGE_FTS_TRIGGERS = """
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_UPDATE BEFORE UPDATE ON `pdf_pages` BEGIN DELETE FROM `pdf_pages_fts` WHERE `docid`=OLD.`rowid`; END;
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_DELETE BEFORE DELETE ON `pdf_pages` BEGIN DELETE FROM `pdf_pages_fts` WHERE `docid`=OLD.`rowid`; END;
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_UPDATE AFTER UPDATE ON `pdf_pages` BEGIN INSERT INTO `pdf_pages_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END;
        CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_INSERT AFTER INSERT ON `pdf_pages` BEGIN INSERT INTO `pdf_pages_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END;
    """

    /**
     * Drops all FTS triggers (used for migration rollback).
     */
    const val DROP_ALL_FTS_TRIGGERS = """
        DROP TRIGGER IF EXISTS books_fts_insert;
        DROP TRIGGER IF EXISTS books_fts_update;
        DROP TRIGGER IF EXISTS books_fts_delete;
        DROP TRIGGER IF EXISTS annotations_fts_insert;
        DROP TRIGGER IF EXISTS annotations_fts_update;
        DROP TRIGGER IF EXISTS annotations_fts_delete;
        DROP TRIGGER IF EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_UPDATE;
        DROP TRIGGER IF EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_DELETE;
        DROP TRIGGER IF EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_UPDATE;
        DROP TRIGGER IF EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_INSERT;
    """

    /**
     * Initial population of FTS tables from existing data.
     * This runs once during migration to index existing books and annotations.
     */
    const val POPULATE_BOOKS_FTS = """
        INSERT INTO books_fts(rowid, title, author, description, genre, series, series_display_name, asset_id)
        SELECT id, title, author, '', genre, seriesId, sequenceDisplayName, assetId
        FROM books;
    """

    const val POPULATE_ANNOTATIONS_FTS = """
        INSERT INTO annotations_fts(rowid, selected_text, note_text, book_id, chapter_index, cfi_start, cfi_end, annotation_id, type, color, created_date)
        SELECT id, selectedText, noteText, assetId, chapterIndex, cfiStart, cfiEnd, annotationId, type, color, createdDate
        FROM annotations;
    """
}