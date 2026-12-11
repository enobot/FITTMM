// When two devices changed things, I combine them palette by palette so nothing
// saved on one of them disappears just because the other one saved last.
import { DEFAULT_ID, MAX_TOMBSTONES } from "./document";

const time = (value) => (value ? Date.parse(value) : 0);
const looks = (p) => JSON.stringify([p.name, p.light, p.dark]);

export function mergeDocuments(local, remote, syncedAt) {
    const resetAt = time(remote.resetAt) >= time(local.resetAt) ? remote.resetAt : local.resetAt;
    // Anything older than a "remove my data" stays removed
    const survives = (stamp) => !resetAt || time(stamp) > time(resetAt);

    const deletions = new Map();
    for (const d of [...remote.deletedPalettes, ...local.deletedPalettes]) {
        const known = deletions.get(d.id);
        if (survives(d.deletedAt) && (!known || time(d.deletedAt) > time(known.deletedAt))) deletions.set(d.id, d);
    }

    const chosen = new Map(remote.palettes.filter((p) => survives(p.updatedAt)).map((p) => [p.id, p]));
    const overwritten = [];
    for (const mine of local.palettes.filter((p) => survives(p.updatedAt))) {
        const theirs = chosen.get(mine.id);
        if (!theirs) {
            chosen.set(mine.id, mine);
            continue;
        }
        const mineIsNewer = time(mine.updatedAt) > time(theirs.updatedAt);
        const bothChanged = time(mine.updatedAt) > time(syncedAt) && time(theirs.updatedAt) > time(syncedAt);
        if (bothChanged && looks(mine) !== looks(theirs)) overwritten.push((mineIsNewer ? theirs : mine).name);
        if (mineIsNewer) chosen.set(mine.id, mine);
    }

    const palettes = [...chosen.values()].filter((p) => {
        const deletion = deletions.get(p.id);
        return !deletion || time(deletion.deletedAt) < time(p.updatedAt);
    });

    const useLocal = survives(local.settingsUpdatedAt) &&
        time(local.settingsUpdatedAt) > time(remote.settingsUpdatedAt);
    const settings = useLocal ? local : remote;
    const activeExists = !/^[0-9a-f]{8}-/.test(settings.activePaletteId) ||
        palettes.some((p) => p.id === settings.activePaletteId);

    const document = {
        schemaVersion: remote.schemaVersion,
        mode: settings.mode,
        activePaletteId: activeExists ? settings.activePaletteId : DEFAULT_ID,
        settingsUpdatedAt: settings.settingsUpdatedAt,
        palettes,
        deletedPalettes: [...deletions.values()]
            .sort((a, b) => time(b.deletedAt) - time(a.deletedAt))
            .slice(0, MAX_TOMBSTONES),
    };
    if (resetAt) document.resetAt = resetAt;
    return { document, overwritten };
}
