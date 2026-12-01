package com.tallertech.app.ui.clients;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ClientValidationTest {
    @Test public void phoneAcceptsEightDigitsWithOptionalPrefixAndFormatting() {
        for (String phone : new String[]{"77770000", "7777-0000", "7777 0000", "+50377770000", "+503 7777-0000", "+503-7777 0000"})
            assertNull(phone, ClientValidation.phoneError(phone));
    }

    @Test public void phoneRejectsEmptyIncompleteTooLongAndInvalid() {
        for (String phone : new String[]{"", "   ", "7", "7777-000", "777700001", "+503 7777-000", "+5037777000011",
                "503 7777-0000", "7777-00a0", "(503)77770000", "---"})
            assertNotNull(phone, ClientValidation.phoneError(phone));
    }

    @Test public void nameRequiresLettersAndAllowsAccentsHyphensApostrophes() {
        for (String name : new String[]{"Ana", "José Pérez", "María-José O'Neil", "Peña", "Taller El Éxito S.A. de C.V.", "Distribuidora 2000"})
            assertNull(name, ClientValidation.nameError(name));
        for (String name : new String[]{"", ".", "...", "123", "- '", "Ana@", "#1"})
            assertNotNull(name, ClientValidation.nameError(name));
    }

    @Test public void addressIsRequired() {
        assertNotNull(ClientValidation.addressError(""));
        assertNotNull(ClientValidation.addressError("   "));
        assertNull(ClientValidation.addressError("Avenida Independencia, Santa Ana"));
    }
}
