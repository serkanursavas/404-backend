package com.squad.squad.service.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PasswordResetCodeTest {

    @Test
    void masksEmail() {
        assertEquals("s***@gmail.com", UserServiceImpl.maskEmail("serkan@gmail.com"));
        assertEquals("a***@x.io", UserServiceImpl.maskEmail("a@x.io"));
        assertEquals("***", UserServiceImpl.maskEmail("bozuk"));
    }
}
