package dk.qlerup.flipclock;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

final class ChristmasCountdown {
    static String label(LocalDate today, int decemberDay, Locale locale) {
        LocalDate christmas = LocalDate.of(today.getYear(), 12, decemberDay);
        if (today.isAfter(christmas)) christmas = christmas.plusYears(1);
        long days = ChronoUnit.DAYS.between(today, christmas);
        boolean danish = "da".equals(locale.getLanguage());
        if (days == 0) return danish ? "Glædelig jul!" : "Merry Christmas!";
        if (danish) return days + (days == 1 ? " dag til jul" : " dage til jul");
        return days + (days == 1 ? " day until Christmas" : " days until Christmas");
    }
}
