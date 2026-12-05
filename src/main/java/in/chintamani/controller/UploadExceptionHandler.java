package in.chintamani.controller;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Spring rejects an oversized upload while parsing the request, before any controller is chosen,
 * so this must be a global handler rather than a method inside the upload controller.
 */
@ControllerAdvice
public class UploadExceptionHandler {

    private final MessageSource messages;

    public UploadExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String fileTooLarge(Model model) {
        model.addAttribute("error", messages.getMessage("upload.error.tooLarge", null, LocaleContextHolder.getLocale()));
        return "billing-upload";
    }
}
