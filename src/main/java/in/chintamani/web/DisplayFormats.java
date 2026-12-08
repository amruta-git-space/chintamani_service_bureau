package in.chintamani.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How values are shown on screen: rupees with Indian digit grouping, dates, and times in IST. */
public final class DisplayFormats {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter
            .ofPattern("dd-MMM-yyyy HH:mm 'IST'", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));

    /** For example ₹1,00,000.00. Java's number formats cannot group by lakh, so it is done here. */
    public String inr(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        String plain = amount.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
        int point = plain.indexOf('.');
        StringBuilder digits = new StringBuilder(plain.substring(0, point));
        // A comma before the last three digits, then before every two digits further left.
        for (int comma = digits.length() - 3; comma > 0; comma -= 2) {
            digits.insert(comma, ',');
        }
        return (amount.signum() < 0 ? "-₹" : "₹") + digits + plain.substring(point);
    }

    public String number(BigDecimal number) {
        return number == null ? "—" : number.stripTrailingZeros().toPlainString();
    }

    public String date(LocalDate date) {
        return date.format(DATE);
    }

    public String dateTime(Instant instant) {
        return DATE_TIME.format(instant);
    }
}
