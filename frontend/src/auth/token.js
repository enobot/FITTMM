import { getFirebase, isFirebaseConfigured } from "./firebase";

/**
 * The token every API call sends as Bearer.
 *
 * Firebase ID tokens only last an hour, and Firebase doesn't refresh them on
 * its own unless something asks. So I ask right before each request:
 * getIdToken() gives back the saved token while it's still good and gets a
 * new one when it's within five minutes of expiring.
 */
export async function currentToken() {
    if (isFirebaseConfigured()) {
        try {
            const { auth } = await getFirebase();
            if (auth.currentUser) {
                const token = await auth.currentUser.getIdToken();
                localStorage.setItem("token", token);
                return token;
            }
        } catch (_) {
            // If Firebase can't answer I still try the saved token below
        }
    }
    return localStorage.getItem("token");
}

/**
 * A token for one particular account, or null once Firebase has another one
 * signed in. Without this, one account's saved data could be sent as another's.
 */
export async function tokenFor(uid) {
    const { auth } = await getFirebase();
    if (auth.currentUser?.uid !== uid) return null;
    return auth.currentUser.getIdToken();
}
