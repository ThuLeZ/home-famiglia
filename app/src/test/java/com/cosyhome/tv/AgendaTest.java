package com.cosyhome.tv;

import org.junit.Before;
import org.junit.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AgendaTest {

    private static final String ICS = "BEGIN:VCALENDAR\r\n"
            + "BEGIN:VEVENT\r\nDTSTART;VALUE=DATE:19800310\r\nRRULE:FREQ=YEARLY\r\nSUMMARY:Compleanno di Marco\r\nEND:VEVENT\r\n"
            + "BEGIN:VEVENT\r\nDTSTART;TZID=Europe/Rome:20261207T203000\r\nSUMMARY:Cena dai nonni\\, porta il dolce\r\nEND:VEVENT\r\n"
            + "BEGIN:VEVENT\r\nDTSTART:20261201T180000Z\r\nRRULE:FREQ=WEEKLY;INTERVAL=1\r\nSUMMARY:Calcetto\r\nEND:VEVENT\r\n"
            + "BEGIN:VEVENT\r\nDTSTART:20260101T100000Z\r\nSUMMARY:Passato\r\nEND:VEVENT\r\n"
            + "BEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20270115\r\nSUMMARY:Troppo lontano\r\nEND:VEVENT\r\n"
            + "BEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20261209\r\nSUMMARY:Un titolo molto lungo che con\r\n tinua sulla riga dopo\r\nEND:VEVENT\r\n"
            + "END:VCALENDAR\r\n";

    @Before
    public void rome() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"));
    }

    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d);
        return c.getTimeInMillis();
    }

    @Test
    public void nextTwoWeeks() {
        long today = day(2026, 12, 5);
        List<Agenda.Event> e = Agenda.upcoming(ICS, today, 14, 10);
        StringBuilder titles = new StringBuilder();
        for (Agenda.Event x : e) titles.append(x.title).append(" | ");
        // Calcetto every Tuesday (Dec 8 and 15), the dinner, the folded title; not the past or far ones.
        assertEquals("Cena dai nonni, porta il dolce | Calcetto | Un titolo molto lungo che continua sulla riga dopo | Calcetto | ",
                titles.toString());
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(e.get(1).start);
        assertEquals(19, c.get(Calendar.HOUR_OF_DAY));   // 18:00 UTC is 19:00 in Rome
        assertEquals(8, c.get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void yearlyBirthday() {
        Agenda.Event birthday = null;
        for (Agenda.Event x : Agenda.upcoming(ICS, day(2027, 3, 1), 14, 10)) {
            if (x.title.startsWith("Compleanno")) birthday = x;
        }
        assertTrue(birthday != null && birthday.allDay);
        assertEquals(day(2027, 3, 10), birthday.start);
    }

    @Test
    public void limit() {
        assertEquals(2, Agenda.upcoming(ICS, day(2026, 12, 5), 14, 2).size());
    }
}
