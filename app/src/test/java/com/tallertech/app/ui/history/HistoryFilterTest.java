package com.tallertech.app.ui.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;

public class HistoryFilterTest {
    private static final TimeZone SV = TimeZone.getTimeZone("America/El_Salvador");

    private static Calendar at(int year, int month, int day, int hour) {
        Calendar date = Calendar.getInstance(SV);
        date.clear();
        date.set(year, month, day, hour, 0, 0);
        return date;
    }

    @Test public void allDatesHasNoLimits() {
        HistoryFilter filter = new HistoryFilter();
        assertEquals(Long.MIN_VALUE, filter.from(at(2026, Calendar.NOVEMBER, 30, 10)));
        assertEquals(Long.MAX_VALUE, filter.to(at(2026, Calendar.NOVEMBER, 30, 10)));
    }

    @Test public void lastSevenDaysIncludesTodayAndSixPreviousDays() {
        HistoryFilter filter = new HistoryFilter();
        filter.dateMode = HistoryFilter.DATES_LAST_7;
        Calendar now = at(2026, Calendar.NOVEMBER, 30, 10);
        assertEquals(at(2026, Calendar.NOVEMBER, 24, 0).getTimeInMillis(), filter.from(now));
        assertEquals(at(2026, Calendar.DECEMBER, 1, 0).getTimeInMillis() - 1, filter.to(now));
        filter.dateMode = HistoryFilter.DATES_LAST_30;
        assertEquals(at(2026, Calendar.NOVEMBER, 1, 0).getTimeInMillis(), filter.from(now));
    }

    @Test public void customRangeUsesWholeLocalDaysFromPickerUtcDates() {
        HistoryFilter filter = new HistoryFilter();
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear(); utc.set(2026, Calendar.NOVEMBER, 10);
        long start = utc.getTimeInMillis();
        utc.set(2026, Calendar.NOVEMBER, 12);
        filter.setCustomRange(start, utc.getTimeInMillis(), SV);
        assertEquals(HistoryFilter.DATES_CUSTOM, filter.dateMode);
        assertEquals(at(2026, Calendar.NOVEMBER, 10, 0).getTimeInMillis(), filter.customFrom);
        assertEquals(at(2026, Calendar.NOVEMBER, 13, 0).getTimeInMillis() - 1, filter.customTo);
    }

    @Test public void activeCountAndClear() {
        HistoryFilter filter = new HistoryFilter();
        assertTrue(filter.isEmpty());
        filter.query = "  ";
        assertTrue(filter.isEmpty());
        filter.statuses.add("Pendiente");
        filter.statuses.add("Completado");
        filter.dateMode = HistoryFilter.DATES_LAST_30;
        filter.query = "laptop";
        assertEquals(3, filter.activeCount());
        assertFalse(filter.isEmpty());
        filter.clear();
        assertTrue(filter.isEmpty());
        assertEquals(0, filter.activeCount());
    }
}
