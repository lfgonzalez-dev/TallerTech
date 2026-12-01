package com.tallertech.app.ui.orders;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Calendar;
import org.junit.Test;

public class OrderDateRulesTest {
    private static Calendar now() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.NOVEMBER, 30, 10, 0, 0);
        return now;
    }

    private static long plus(int field, int amount) {
        Calendar date = now();
        date.add(field, amount);
        return date.getTimeInMillis();
    }

    @Test public void pastTodayAndFutureWithinOneYearAreValid() {
        assertNull(OrderDateRules.error(plus(Calendar.YEAR, -3), now()));
        assertNull(OrderDateRules.error(now().getTimeInMillis(), now()));
        assertNull(OrderDateRules.error(plus(Calendar.DAY_OF_MONTH, 10), now()));
        assertNull(OrderDateRules.error(plus(Calendar.YEAR, 1), now()));
    }

    @Test public void moreThanOneYearAheadIsRejected() {
        Calendar tooFar = now();
        tooFar.add(Calendar.YEAR, 1);
        tooFar.add(Calendar.DAY_OF_MONTH, 1);
        assertNotNull(OrderDateRules.error(tooFar.getTimeInMillis(), now()));
    }
}
