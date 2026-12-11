// jest-dom adds custom jest matchers for asserting on DOM nodes.
// allows you to do things like:
// expect(element).toHaveTextContent(/react/i)
// learn more: https://github.com/testing-library/jest-dom
import '@testing-library/jest-dom';

// Browsers have Web Crypto, but the test environment doesn't, so I borrow Node's
if (!window.crypto) {
    Object.defineProperty(window, "crypto", { value: require("crypto").webcrypto });
}
