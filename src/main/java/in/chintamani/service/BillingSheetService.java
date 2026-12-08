package in.chintamani.service;

import in.chintamani.dto.BillingSheetCheck;
import in.chintamani.dto.BillingSummary;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.UploadedBillingWorkbook;
import in.chintamani.dto.ValidationResult;
import in.chintamani.validator.BillingSheetStructureValidator;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Entry point for checking the sheet an operator selected: reads it, checks its structure, then builds the bills.
 */
@Service
public class BillingSheetService {

    private final BillingSheetReader reader;
    private final BillingSheetStructureValidator structureValidator;
    private final BillingGroupService groupService;

    public BillingSheetService(BillingSheetReader reader, BillingSheetStructureValidator structureValidator,
                               BillingGroupService groupService) {
        this.reader = reader;
        this.structureValidator = structureValidator;
        this.groupService = groupService;
    }

    public BillingSheetCheck check(UploadedBillingWorkbook uploaded, String sheetName) {
        // The bytes were already opened successfully at upload, so a failure here is unexpected.
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(uploaded.content()))) {
            RawBillingSheet sheet = reader.read(workbook, sheetName);
            ValidationResult structure = structureValidator.validate(sheet);
            BillingSummary summary = structure.hasBlockingErrors() ? null : groupService.summarise(sheet);
            return new BillingSheetCheck(sheet, structure, summary);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not reopen the uploaded workbook " + uploaded.fileName(), e);
        }
    }
}
