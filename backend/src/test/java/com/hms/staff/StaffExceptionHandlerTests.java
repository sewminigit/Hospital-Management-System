package com.hms.staff;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StaffExceptionHandlerTests {
    private final StaffExceptionHandler handler = new StaffExceptionHandler();

    @Test void mapsMissingResourcesToNotFoundAndBusinessConflictsToConflict() {
        assertEquals(404, handler.notFound(new StaffNotFoundException("Staff member not found.")).getStatusCode().value());
        assertEquals(409, handler.conflict(new StaffManagementException("Staff ID already exists.")).getStatusCode().value());
    }
}
