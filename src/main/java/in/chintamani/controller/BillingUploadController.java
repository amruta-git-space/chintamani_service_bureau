package in.chintamani.controller;

import in.chintamani.dto.BillFilter;
import in.chintamani.dto.BillingSheetCheck;
import in.chintamani.dto.UploadedBillingWorkbook;
import in.chintamani.service.BillingSheetService;
import in.chintamani.service.BillingUploadService;
import in.chintamani.service.InvalidBillingWorkbookException;
import in.chintamani.web.DisplayFormats;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/billing")
public class BillingUploadController {

    static final String SESSION_WORKBOOK = "uploadedBillingWorkbook";
    static final String SESSION_SELECTED_SHEET = "selectedBillingSheet";

    private static final String UPLOAD_VIEW = "billing-upload";
    private static final String REDIRECT_UPLOAD = "redirect:/billing/upload";
    private static final String REDIRECT_SHEETS = "redirect:/billing/sheets";

    private final BillingUploadService billingUploadService;
    private final BillingSheetService billingSheetService;

    private final MessageSource messages;

    public BillingUploadController(BillingUploadService billingUploadService,
                                   BillingSheetService billingSheetService,
                                   MessageSource messages) {
        this.billingUploadService = billingUploadService;
        this.billingSheetService = billingSheetService;
        this.messages = messages;
    }

    @GetMapping("/upload")
    public String showUploadForm(@RequestParam(name = "expired", required = false) String expired,
                                 HttpSession session, Model model) {
        session.removeAttribute(SESSION_WORKBOOK);
        session.removeAttribute(SESSION_SELECTED_SHEET);
        if (expired != null) {
            model.addAttribute("error", message("upload.error.expired"));
        }
        return UPLOAD_VIEW;
    }

    @PostMapping("/upload")
    public String upload(@RequestParam(name = "file", required = false) MultipartFile file,
                         HttpSession session, Model model) {
        try {
            session.setAttribute(SESSION_WORKBOOK, billingUploadService.readWorkbook(file));
            session.removeAttribute(SESSION_SELECTED_SHEET);
            return REDIRECT_SHEETS;
        } catch (InvalidBillingWorkbookException e) {
            model.addAttribute("error", e.getMessage());
            return UPLOAD_VIEW;
        }
    }

    @GetMapping("/sheets")
    public String showSheets(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        UploadedBillingWorkbook workbook = (UploadedBillingWorkbook) session.getAttribute(SESSION_WORKBOOK);
        if (workbook == null) {
            return uploadExpired(redirectAttributes);
        }
        model.addAttribute("fileName", workbook.fileName());
        model.addAttribute("sheetNames", workbook.sheetNames());
        return "billing-sheet-select";
    }

    @PostMapping("/sheets")
    public String selectSheet(@RequestParam(name = "sheet", required = false) String sheet,
                              HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        UploadedBillingWorkbook workbook = (UploadedBillingWorkbook) session.getAttribute(SESSION_WORKBOOK);
        if (workbook == null) {
            return uploadExpired(redirectAttributes);
        }
        if (sheet == null || !workbook.sheetNames().contains(sheet)) {
            model.addAttribute("error", message("period.error.required"));
            model.addAttribute("fileName", workbook.fileName());
            model.addAttribute("sheetNames", workbook.sheetNames());
            return "billing-sheet-select";
        }
        session.setAttribute(SESSION_SELECTED_SHEET, sheet);
        return "redirect:/billing/sheets/selected";
    }

    @GetMapping("/sheets/selected")
    public String showSelectedSheet(@RequestParam(name = "sendBill", required = false) String sendBill,
                                    @RequestParam(name = "status", required = false) String status,
                                    @RequestParam(name = "client", required = false) String client,
                                    HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        UploadedBillingWorkbook workbook = (UploadedBillingWorkbook) session.getAttribute(SESSION_WORKBOOK);
        String sheet = (String) session.getAttribute(SESSION_SELECTED_SHEET);
        if (workbook == null) {
            return uploadExpired(redirectAttributes);
        }
        if (sheet == null) {
            return REDIRECT_SHEETS;
        }
        model.addAttribute("fileName", workbook.fileName());
        model.addAttribute("sheetName", sheet);
        BillingSheetCheck check = billingSheetService.check(workbook, sheet);
        model.addAttribute("check", check);
        model.addAttribute("uploadedAt", workbook.uploadedAt());
        model.addAttribute("fmt", new DisplayFormats());
        if (!check.blocked()) {
            BillFilter filter = new BillFilter(sendBill, status, client);
            model.addAttribute("filter", filter);
            model.addAttribute("shown", filter.apply(check.summary().bills()));
        }
        return "billing-sheet-selected";
    }

    private String uploadExpired(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error", message("upload.error.expired"));
        return REDIRECT_UPLOAD;
    }

    private String message(String key) {
        return messages.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
