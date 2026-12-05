# The API runs on Render, which has no Google Cloud credentials. I want to make
# sure checking a real (non-emulator) sign-in token never needs them, because
# that's exactly what broke every signed-in request the first time I deployed.
import firebase_admin
import pytest

from core import firebase_auth


def test_TC31_token_check_needs_no_cloud_credentials(monkeypatch):
    # Act like production: no emulator and no Google credentials file
    monkeypatch.delenv("FIREBASE_AUTH_EMULATOR_HOST", raising=False)
    monkeypatch.delenv("GOOGLE_APPLICATION_CREDENTIALS", raising=False)
    # I start from a fresh Firebase app so this test doesn't reuse an old one
    monkeypatch.setattr(firebase_auth, "_app", None)
    try:
        # A broken token should be turned away as an invalid token (a 401 for
        # the user), not crash while looking for credentials
        with pytest.raises(firebase_auth.InvalidFirebaseToken):
            firebase_auth.verify_id_token("not-a-real-token")
    finally:
        # Since other tests may set up their own app, I remove the one I made
        if firebase_auth._app is not None:
            firebase_admin.delete_app(firebase_auth._app)
