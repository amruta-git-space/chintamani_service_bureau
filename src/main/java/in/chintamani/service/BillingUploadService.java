package in.chintamani.service;

import in.chintamani.dto.UploadedBillingWorkbook;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class BillingUploadService {

    static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

    private final MessageSource messages;

    public BillingUploadService(MessageSource messages) {
        this.messages = messages;
    }

    public UploadedBillingWorkbook readWorkbook(MultipartFile file) {
        if (file == null || isBlank(file.getOriginalFilename())) {
            throw invalid("upload.error.noFile");
        }
        if (file.isEmpty()) {
            throw invalid("upload.error.empty");
        }

        String fileName = stripPath(file.getOriginalFilename());
        validateExtension(fileName);

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw invalid("upload.error.tooLarge");
        }

        byte[] content = readBytes(file);
        return new UploadedBillingWorkbook(fileName, content, readVisibleSheetNames(content), Instant.now());
    }

    private void validateExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            return;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            throw invalid("upload.error.wrongType.chosen", fileName.substring(dot));
        }
        throw invalid("upload.error.wrongType");
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw invalid("upload.error.notReadable");
        }
    }

    private List<String> readVisibleSheetNames(byte[] content) {
        List<String> names = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                if (workbook.getSheetVisibility(i) == SheetVisibility.VISIBLE) {
                    names.add(workbook.getSheetName(i));
                }
            }
        } catch (EncryptedDocumentException e) {
            throw invalid("upload.error.password");
        } catch (IOException | RuntimeException e) {
            throw invalid("upload.error.notExcel");
        }

        if (names.isEmpty()) {
            throw invalid("upload.error.noSheets");
        }
        return names;
    }

    private InvalidBillingWorkbookException invalid(String messageKey, Object... args) {
        return new InvalidBillingWorkbookException(messages.getMessage(messageKey, args, LocaleContextHolder.getLocale()));
    }

    private String stripPath(String name) {
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return slash >= 0 ? name.substring(slash + 1) : name;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
