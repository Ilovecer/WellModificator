package im.com.wellmodificator;

import java.util.concurrent.TimeUnit;

final class TimeUtil {

    private static final String FOREVER_TEXT = "\u041D\u0430\u0432\u0441\u0435\u0433\u0434\u0430";
    private static final String SHORT_FORMAT = "%02d\u0447 %02d\u043C %02d\u0441";
    private static final String LONG_FORMAT = "%d\u0434 %02d\u0447 %02d\u043C %02d\u0441";

    private TimeUtil() {
    }

    static String formatRemaining(long millis) {
        if (millis == ModifierDefinition.FOREVER) {
            return FOREVER_TEXT;
        }

        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long days = TimeUnit.SECONDS.toDays(seconds);
        seconds -= TimeUnit.DAYS.toSeconds(days);

        long hours = TimeUnit.SECONDS.toHours(seconds);
        seconds -= TimeUnit.HOURS.toSeconds(hours);

        long minutes = TimeUnit.SECONDS.toMinutes(seconds);
        seconds -= TimeUnit.MINUTES.toSeconds(minutes);

        if (days > 0L) {
            return String.format(LONG_FORMAT, days, hours, minutes, seconds);
        }
        return String.format(SHORT_FORMAT, hours, minutes, seconds);
    }
}
