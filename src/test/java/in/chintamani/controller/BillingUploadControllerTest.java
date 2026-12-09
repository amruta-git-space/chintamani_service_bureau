package in.chintamani.controller;

import in.chintamani.TestMessages;
import in.chintamani.config.SecurityConfig;
import in.chintamani.dto.BillingSheetCheck;
import in.chintamani.dto.RawBillingSheet;
import in.chintamani.dto.UploadedBillingWorkbook;
import in.chintamani.dto.ValidationIssue;
import in.chintamani.dto.ValidationResult;
import in.chintamani.dto.ValidationRule;
import in.chintamani.service.BillingGroupService;
import in.chintamani.service.BillingSheetReader;
import in.chintamani.service.BillingSheetService;
import in.chintamani.service.BillingUploadService;
import in.chintamani.service.InvalidBillingWorkbookException;
import in.chintamani.validator.BillingBillValidator;
import in.chintamani.validator.BillingLineValidator;
import in.chintamani.validator.BillingSheetStructureValidator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(BillingUploadController.class)
@Import(SecurityConfig.class)
class BillingUploadControllerTest {

    private static final String SHEET = "Jul 15-30";
    private static final String VALID_FILE = "Bill_Q3_2026-27.xlsx";
    private static final String INVALID_FILE = "Bill_Q2_2026-27.xlsx";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BillingUploadService billingUploadService;

    @MockitoBean
    private BillingSheetService billingSheetService;

    private final UploadedBillingWorkbook workbook = new UploadedBillingWorkbook("Bill.xlsx", new byte[]{1},
            List.of(SHEET, "Aug 01-15"), Instant.parse("2026-07-31T04:30:00Z"));

    private MockMultipartFile excelFile() {
        return new MockMultipartFile("file", "Bill.xlsx", "application/octet-stream", new byte[]{1});
    }

    private MockHttpSession sessionWithWorkbook() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(BillingUploadController.SESSION_WORKBOOK, workbook);
        return session;
    }

    private MockHttpSession sessionWithSelectedSheet() {
        MockHttpSession session = sessionWithWorkbook();
        session.setAttribute(BillingUploadController.SESSION_SELECTED_SHEET, SHEET);
        return session;
    }

    /** The real result for the "Jul 15-30" sheet of a test workbook. */
    private static BillingSheetCheck checkOf(String file) {
        BillingSheetService service = new BillingSheetService(new BillingSheetReader(),
                new BillingSheetStructureValidator(TestMessages.source()),
                new BillingGroupService(new BillingLineValidator(TestMessages.source()),
                        new BillingBillValidator(TestMessages.source())));
        try {
            byte[] content = Files.readAllBytes(Path.of("src/test/resources", file));
            return service.check(new UploadedBillingWorkbook(file, content, List.of(SHEET), Instant.EPOCH), SHEET);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Opens the summary of a test workbook with the given filter parameters, as name and value pairs. */
    private ResultActions summaryOf(String file, String... params) throws Exception {
        given(billingSheetService.check(workbook, SHEET)).willReturn(checkOf(file));
        MockHttpServletRequestBuilder page = get("/billing/sheets/selected").session(sessionWithSelectedSheet());
        for (int i = 0; i < params.length; i += 2) {
            page.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(page).andExpect(status().isOk());
    }

    @Test
    void uploadFormIsShown() throws Exception {
        mockMvc.perform(get("/billing/upload"))
                .andExpect(status().isOk())
                .andExpect(view().name("billing-upload"))
                .andExpect(content().string(containsString("type=\"file\"")));
    }

    @Test
    void successfulUploadRedirectsToSheetSelectionAndKeepsWorkbookInSession() throws Exception {
        given(billingUploadService.readWorkbook(any())).willReturn(workbook);

        mockMvc.perform(multipart("/billing/upload").file(excelFile()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/billing/sheets"))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_WORKBOOK, workbook));
    }

    @Test
    void rejectedUploadShowsMessageOnSamePage() throws Exception {
        given(billingUploadService.readWorkbook(any()))
                .willThrow(new InvalidBillingWorkbookException("Only Excel files (.xlsx or .xls) can be uploaded."));

        mockMvc.perform(multipart("/billing/upload").file(excelFile()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("billing-upload"))
                .andExpect(content().string(containsString("Only Excel files")))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_WORKBOOK, (Object) null));
    }

    @Test
    void sheetSelectionShowsBillingPeriodDropdownWithoutPreselection() throws Exception {
        mockMvc.perform(get("/billing/sheets").session(sessionWithWorkbook()))
                .andExpect(status().isOk())
                .andExpect(view().name("billing-sheet-select"))
                .andExpect(content().string(containsString("Billing Period")))
                .andExpect(content().string(containsString("-- Select a billing period --")))
                .andExpect(content().string(containsString(SHEET)))
                .andExpect(content().string(containsString("Aug 01-15")))
                .andExpect(content().string(containsString("Bill.xlsx")));
    }

    @Test
    void sheetSelectionWithoutUploadRedirectsToUploadPage() throws Exception {
        mockMvc.perform(get("/billing/sheets"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/billing/upload"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void choosingNoSheetShowsMessage() throws Exception {
        mockMvc.perform(post("/billing/sheets").with(csrf()).session(sessionWithWorkbook()))
                .andExpect(status().isOk())
                .andExpect(view().name("billing-sheet-select"))
                .andExpect(content().string(containsString("Please select a billing period.")));
    }

    @Test
    void choosingSheetNotInWorkbookIsRejected() throws Exception {
        mockMvc.perform(post("/billing/sheets").with(csrf()).param("sheet", "Other").session(sessionWithWorkbook()))
                .andExpect(status().isOk())
                .andExpect(view().name("billing-sheet-select"))
                .andExpect(content().string(containsString("Please select a billing period.")))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_SELECTED_SHEET, (Object) null));
    }

    @Test
    void choosingValidSheetRedirectsToSummary() throws Exception {
        mockMvc.perform(post("/billing/sheets").with(csrf()).param("sheet", SHEET).session(sessionWithWorkbook()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/billing/sheets/selected"))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_SELECTED_SHEET, SHEET));
    }

    @Test
    void postingSheetWithoutUploadRedirectsToUploadPage() throws Exception {
        mockMvc.perform(post("/billing/sheets").with(csrf()).param("sheet", SHEET))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/billing/upload"));
    }

    @Test
    void summaryShowsHeaderBillsAndLineItems() throws Exception {
        summaryOf(VALID_FILE)
                .andExpect(content().string(containsString("Bill.xlsx")))
                .andExpect(content().string(containsString("15-Jul-2026 to 30-Jul-2026")))
                .andExpect(content().string(containsString("31-Jul-2026 10:00 IST")))
                .andExpect(content().string(containsString("3 bills: 3 valid, 0 invalid")))
                .andExpect(content().string(containsString("₹33,900.00")))
                .andExpect(content().string(containsString("id=\"bill-20260730-0001\"")))
                .andExpect(content().string(containsString("₹19,500.00")))
                .andExpect(content().string(containsString("9812345678")))
                .andExpect(content().string(containsString("<details class=\"toggle\">")))
                .andExpect(content().string(containsString("₹10,500.00")))
                .andExpect(content().string(containsString("href=\"#bill-20260730-0001\"")))
                .andExpect(content().string(containsString("will not be sent")))
                .andExpect(content().string(not(containsString("Showing"))));
    }

    @Test
    void invalidBillsAreHighlightedAndTotalledSeparately() throws Exception {
        summaryOf(INVALID_FILE)
                .andExpect(content().string(containsString("3 bills: 0 valid, 3 invalid")))
                .andExpect(content().string(containsString("class=\"invalid\"")))
                .andExpect(content().string(containsString("Total of Invalid bills")))
                .andExpect(content().string(containsString("Client Phone must be exactly 10 digits")));
    }

    @Test
    void sendBillFilterListsOnlyMatchingBillsButKeepsSheetTotals() throws Exception {
        summaryOf(VALID_FILE, "sendBill", "no")
                .andExpect(content().string(containsString("Showing 1 of 3 bills, total ₹8,400.00")))
                .andExpect(content().string(containsString("id=\"bill-20260730-0003\"")))
                .andExpect(content().string(not(containsString("id=\"bill-20260730-0001\""))))
                .andExpect(content().string(containsString("₹33,900.00")))
                // The warning of the hidden first bill stays listed, with a link that clears the filter.
                .andExpect(content().string(containsString("href=\"/billing/sheets/selected#bill-20260730-0001\"")));
    }

    @Test
    void statusAndClientFiltersCombine() throws Exception {
        summaryOf(VALID_FILE, "status", "valid", "client", "  john ")
                .andExpect(content().string(containsString("Showing 1 of 3 bills, total ₹19,500.00")));

        summaryOf(VALID_FILE, "status", "invalid")
                .andExpect(content().string(containsString("No bills match these filters.")));
    }

    @Test
    void blockingErrorsAreListedAndNoBillDataIsShown() throws Exception {
        ValidationIssue issue = ValidationIssue.of(TestMessages.source(), ValidationRule.S_03, null, 1, "A", null,
                "A1", "Billing Start Date", "Start Date");
        given(billingSheetService.check(workbook, SHEET)).willReturn(new BillingSheetCheck(
                RawBillingSheet.empty(SHEET), new ValidationResult(List.of(issue)), null));

        mockMvc.perform(get("/billing/sheets/selected").session(sessionWithSelectedSheet()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This sheet cannot be processed yet")))
                .andExpect(content().string(containsString("Cell A1")))
                .andExpect(content().string(containsString("must say")))
                .andExpect(content().string(containsString("Choose another sheet")))
                .andExpect(content().string(not(containsString("Grand total"))))
                .andExpect(content().string(not(containsString("Billing Reference"))));
    }

    @Test
    void bothFormsCarryACsrfToken() throws Exception {
        mockMvc.perform(get("/billing/upload"))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mockMvc.perform(get("/billing/sheets").session(sessionWithWorkbook()))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void postsWithoutATokenAreRejectedAndChangeNothing() throws Exception {
        MockHttpSession session = sessionWithWorkbook();

        mockMvc.perform(post("/billing/sheets").param("sheet", SHEET).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/billing/upload?expired"))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_SELECTED_SHEET, (Object) null));

        mockMvc.perform(multipart("/billing/upload").file(excelFile()))
                .andExpect(redirectedUrl("/billing/upload?expired"));
        verify(billingUploadService, never()).readWorkbook(any());
    }

    @Test
    void uploadFormAfterARejectedTokenSaysTheUploadExpired() throws Exception {
        mockMvc.perform(get("/billing/upload").param("expired", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your upload has expired.")));
    }

    @Test
    void openingUploadFormClearsPreviousUpload() throws Exception {
        MockHttpSession session = sessionWithWorkbook();

        mockMvc.perform(get("/billing/upload").session(session))
                .andExpect(request().sessionAttribute(BillingUploadController.SESSION_WORKBOOK, (Object) null));
    }
}
