package com.fittmm.app.logic;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * FITTMM Android – sign-in input checks and Firebase error wording
 * TC-A20  Email shape check
 * TC-A21  Firebase error codes become plain messages
 * TC-A22  Sign-in form problems are reported before Firebase is asked
 */
public class AuthRulesTest {

    @Test
    public void emailShape() {
        assertTrue(AuthRules.isValidEmail("a@b.co"));
        assertTrue(AuthRules.isValidEmail("  Mixed.Case+tag@Example.com "));
        assertFalse(AuthRules.isValidEmail(null));
        assertFalse(AuthRules.isValidEmail(""));
        assertFalse(AuthRules.isValidEmail("no-at-sign"));
        assertFalse(AuthRules.isValidEmail("a@b"));
        assertFalse(AuthRules.isValidEmail("a b@c.com"));
        assertFalse(AuthRules.isValidEmail("@c.com"));
    }

    @Test
    public void firebaseCodesBecomeMessages() {
        assertEquals("Wrong email or password.", AuthRules.messageForCode("ERROR_INVALID_CREDENTIAL"));
        assertEquals("Wrong email or password.", AuthRules.messageForCode("ERROR_WRONG_PASSWORD"));
        assertEquals("Wrong email or password.", AuthRules.messageForCode("ERROR_USER_NOT_FOUND"));
        assertEquals("That email already has an account. Log in instead.",
                AuthRules.messageForCode("ERROR_EMAIL_ALREADY_IN_USE"));
        assertEquals("Use at least 8 characters with a letter and a number.",
                AuthRules.messageForCode("ERROR_WEAK_PASSWORD"));
        assertEquals("Can't reach the sign-in service. Check your connection and try again.",
                AuthRules.messageForCode("ERROR_NETWORK_REQUEST_FAILED"));
        assertEquals("Too many attempts. Wait a few minutes and try again.",
                AuthRules.messageForCode("ERROR_TOO_MANY_REQUESTS"));
        assertEquals("Email sign-in isn't turned on for this app yet.",
                AuthRules.messageForCode("ERROR_OPERATION_NOT_ALLOWED"));
        assertEquals("This account has been disabled.", AuthRules.messageForCode("ERROR_USER_DISABLED"));
        assertEquals("For safety, log out and log in again, then retry.",
                AuthRules.messageForCode("ERROR_REQUIRES_RECENT_LOGIN"));
    }

    @Test
    public void unknownOrMissingCodeGetsGenericMessage() {
        assertEquals("Couldn't sign in. Try again.", AuthRules.messageForCode("SOMETHING_NEW"));
        assertEquals("Couldn't sign in. Try again.", AuthRules.messageForCode(null));
    }

    @Test
    public void loginFormChecks() {
        assertNull(AuthRules.loginProblem("a@b.co", "x"));
        assertEquals("Enter a valid email address.", AuthRules.loginProblem("nope", "x"));
        assertEquals("Enter your password.", AuthRules.loginProblem("a@b.co", ""));
        assertEquals("Enter your password.", AuthRules.loginProblem("a@b.co", null));
    }

    @Test
    public void signupFormChecks() {
        assertNull(AuthRules.signupProblem("a@b.co", "abcdefg1"));
        assertEquals("Enter a valid email address.", AuthRules.signupProblem("", "abcdefg1"));
        assertEquals("Use at least 8 characters.", AuthRules.signupProblem("a@b.co", "abc1"));
    }

    @Test
    public void resetNeedsValidEmail() {
        assertNull(AuthRules.resetProblem("a@b.co"));
        assertEquals("Enter your email above, then tap Forgot password.", AuthRules.resetProblem(" "));
        assertEquals("Enter a valid email address.", AuthRules.resetProblem("x"));
    }
}
