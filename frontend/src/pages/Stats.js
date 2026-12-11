import React, { useEffect, useMemo, useState } from "react";
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import TopNav from "../components/TopNav";
import { getVisitCounts } from "../api/statsApi";
import { useTheme } from "../theme";
import "./Volume.css";
import "./Stats.css";

// Visitor counts for the website and the Android app. The API only answers
// for the accounts listed in STATS_ADMIN_EMAILS, so everyone else sees a note.

const RANGES = [
    { days: 7, label: "7 days" },
    { days: 30, label: "30 days" },
    { days: 90, label: "90 days" },
];

const APPS = [
    { key: "web", label: "Website" },
    { key: "android", label: "Android app" },
];

const COLUMNS = [
    { key: "today", label: "Today" },
    { key: "last_7_days", label: "Last 7 days" },
    { key: "last_30_days", label: "Last 30 days" },
    { key: "all_time", label: "All kept days" },
    { key: "signed_in_last_30_days", label: "Signed-in accounts, 30 days" },
];

function readVars(names) {
    const style = getComputedStyle(document.documentElement);
    return Object.fromEntries(names.map((n) => [n, style.getPropertyValue(`--${n}`).trim()]));
}

function shortDate(iso) {
    const [y, m, d] = iso.split("-").map(Number);
    return new Date(y, m - 1, d).toLocaleDateString("en-US", { month: "short", day: "numeric" });
}

function Stats() {
    const { themeKey } = useTheme();
    const [days, setDays] = useState(30);
    const [data, setData] = useState(null);
    const [error, setError] = useState("");

    useEffect(() => {
        let cancelled = false;
        setError("");
        getVisitCounts(days)
            .then((counts) => !cancelled && setData(counts))
            .catch((err) => {
                if (cancelled) return;
                setData(null);
                setError(err.status === 403 ? "Only the site owner can see visitor counts." : err.message);
            });
        return () => {
            cancelled = true;
        };
    }, [days]);

    // Recharts draws SVG attributes, so I resolve the theme's colors here
    const colors = useMemo(
        () => readVars(["action", "plate-green", "rule", "ink-soft", "concrete"]),
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [themeKey]
    );

    return (
        <div className="page">
            <TopNav />
            <main className="vol">
                <header className="vol-head">
                    <div>
                        <h1 className="f-display vol-title">Visitors</h1>
                        <p className="vol-sub">
                            How many browsers and phones opened FITTMM. Each one counts once a day, whether or not
                            someone signed in. Days are in UTC.
                        </p>
                    </div>
                    <div className="vol-range" role="radiogroup" aria-label="Date range">
                        {RANGES.map((r) => (
                            <button
                                key={r.days}
                                type="button"
                                role="radio"
                                aria-checked={days === r.days}
                                className="vol-range-btn"
                                onClick={() => setDays(r.days)}
                            >
                                {r.label}
                            </button>
                        ))}
                    </div>
                </header>

                {error ? (
                    <p className="f-alert" role="alert">
                        {error}
                    </p>
                ) : null}

                {!data && !error ? <p role="status">Counting visitors…</p> : null}

                {data ? (
                    <>
                        <section className="vol-panel" aria-labelledby="stats-totals">
                            <h2 id="stats-totals" className="vol-h2">
                                Visitors per app
                            </h2>
                            <div className="stats-table-wrap">
                                <table className="stats-table">
                                    <thead>
                                        <tr>
                                            <th scope="col">App</th>
                                            {COLUMNS.map((c) => (
                                                <th key={c.key} scope="col">
                                                    {c.label}
                                                </th>
                                            ))}
                                        </tr>
                                    </thead>
                                    <tbody>
                                        {APPS.map((app) => (
                                            <tr key={app.key}>
                                                <th scope="row">{app.label}</th>
                                                {COLUMNS.map((c) => (
                                                    <td key={c.key} className="f-num">
                                                        {(data.platforms[app.key]?.[c.key] ?? 0).toLocaleString("en-US")}
                                                    </td>
                                                ))}
                                            </tr>
                                        ))}
                                    </tbody>
                                </table>
                            </div>
                            <p className="stats-note">
                                {data.accounts.toLocaleString("en-US")} {data.accounts === 1 ? "account" : "accounts"} in
                                total. Someone who uses both the website and the app counts once in each row.
                            </p>
                        </section>

                        <section className="vol-panel stats-chart-panel" aria-labelledby="stats-daily">
                            <h2 id="stats-daily" className="vol-h2">
                                Visitors per day
                            </h2>
                            <div className="vol-chart" style={{ height: 260 }}>
                                <ResponsiveContainer width="100%" height="100%">
                                    <BarChart data={data.daily} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
                                        <CartesianGrid vertical={false} stroke={colors.rule} />
                                        <XAxis
                                            dataKey="day"
                                            tickFormatter={shortDate}
                                            tick={{ fill: colors["ink-soft"], fontSize: 12 }}
                                            axisLine={{ stroke: colors.rule }}
                                            tickLine={false}
                                            interval="preserveStartEnd"
                                            minTickGap={16}
                                        />
                                        <YAxis
                                            allowDecimals={false}
                                            tick={{ fill: colors["ink-soft"], fontSize: 12 }}
                                            axisLine={false}
                                            tickLine={false}
                                            width={40}
                                        />
                                        <Tooltip cursor={{ fill: colors.concrete }} labelFormatter={shortDate} />
                                        <Legend />
                                        <Bar dataKey="web" name="Website" fill={colors.action} radius={[4, 4, 0, 0]} />
                                        <Bar dataKey="android" name="Android app" fill={colors["plate-green"]} radius={[4, 4, 0, 0]} />
                                    </BarChart>
                                </ResponsiveContainer>
                            </div>
                        </section>
                    </>
                ) : null}
            </main>
        </div>
    );
}

export default Stats;
