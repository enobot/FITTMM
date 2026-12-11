import React, { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import TopNav from "./TopNav";
import TargetFields from "../plan/TargetFields";
import {
  GOALS,
  MAX_FOCUS,
  MUSCLES,
  POOL,
  REASONS,
  SOURCES,
  SPLITS,
  recommendPlan,
  swapExercise,
  weeklySets,
} from "../plan/recommend";
import { PLAN_DAY_ORDER } from "../plan/days";
import { useExerciseCatalog, nameKey } from "../hooks/useExerciseCatalog";
import "./RecommendWorkout.css";

const DEFAULT_FORM = { goal: "growth", focus: [], days: 3, split: "full" };

function suggestionFor(form) {
  const plan = recommendPlan(form);
  return {
    ...plan,
    form,
    days: plan.days.map((day) => ({
      ...day,
      // Each row keeps its own id so a swap or a move doesn't remount it
      exercises: day.exercises.map((e, n) => ({ ...e, id: `${day.day}-${n}`, picked: true })),
    })),
  };
}

/** The plan builder's shape: exercise names and targets for each day. */
export function toEditorState(plan) {
  const selectedByDay = {};
  const planTargets = {};
  plan.days.forEach((day) => {
    const picked = day.exercises.filter((e) => e.picked);
    if (!picked.length) return;
    selectedByDay[day.day] = picked.map((e) => e.name);
    planTargets[day.day] = Object.fromEntries(
      picked.map(({ name, sets, reps, reps_max, rest_seconds, progression }) => [
        name,
        { sets, reps, reps_max, rest_seconds, progression },
      ])
    );
  });
  const goal = GOALS.find((g) => g.id === plan.form.goal).label;
  const split = SPLITS[plan.form.split].label;
  const focus = MUSCLES.filter((m) => plan.form.focus.includes(m.id)).map((m) => m.label);
  return {
    source: "recommend",
    selectedByDay,
    planTargets,
    workoutDays: PLAN_DAY_ORDER.filter((d) => selectedByDay[d]),
    planMeta: {
      planName: `${goal} · ${split}`,
      focus: focus.length ? `Focus: ${focus.join(", ")}` : "",
      notes: `${plan.days.length} days a week`,
    },
  };
}

function RecommendWorkout() {
  const navigate = useNavigate();
  const location = useLocation();
  const { byName } = useExerciseCatalog();
  const [form, setForm] = useState(location.state?.form || DEFAULT_FORM);
  const [plan, setPlan] = useState(null);

  const set = (patch) => {
    setForm((prev) => {
      const next = { ...prev, ...patch };
      const allowed = SPLITS[next.split].days;
      if (!allowed.includes(next.days)) {
        next.days = allowed.reduce((a, b) => (Math.abs(b - next.days) < Math.abs(a - next.days) ? b : a));
      }
      return next;
    });
  };

  const toggleFocus = (id) =>
    set({ focus: form.focus.includes(id) ? form.focus.filter((m) => m !== id) : [...form.focus, id] });

  const submit = (e) => {
    e.preventDefault();
    setPlan(suggestionFor(form));
  };

  const updateDay = (index, change) =>
    setPlan((prev) => ({
      ...prev,
      days: prev.days.map((d, n) => (n === index ? change(d) : d)),
    }));

  const updateExercise = (dayIndex, id, patch) =>
    updateDay(dayIndex, (d) => ({
      ...d,
      exercises: d.exercises.map((e) => (e.id === id ? { ...e, ...patch } : e)),
    }));

  const picked = plan
    ? plan.days.map((d) => ({ ...d, exercises: d.exercises.filter((e) => e.picked) }))
    : [];
  const totals = weeklySets(picked);
  const anyPicked = picked.some((d) => d.exercises.length);

  return (
    <div className="recommend">
      <TopNav />
      <main className="recommend-main">
        <h1 className="f-display recommend-title">Recommend a workout</h1>

        <form className="f-panel recommend-form" onSubmit={submit}>
          <fieldset>
            <legend>Goal</legend>
            <div className="recommend-chips">
              {GOALS.map((g) => (
                <label key={g.id} className="recommend-chip">
                  <input type="radio" name="goal" checked={form.goal === g.id} onChange={() => set({ goal: g.id })} />
                  {g.label}
                </label>
              ))}
            </div>
          </fieldset>

          <fieldset>
            <legend>Focus muscles (up to {MAX_FOCUS}, optional)</legend>
            <div className="recommend-chips">
              {MUSCLES.map((m) => {
                const on = form.focus.includes(m.id);
                return (
                  <label key={m.id} className="recommend-chip">
                    <input
                      type="checkbox"
                      checked={on}
                      disabled={!on && form.focus.length >= MAX_FOCUS}
                      onChange={() => toggleFocus(m.id)}
                    />
                    {m.label}
                  </label>
                );
              })}
            </div>
          </fieldset>

          <div className="recommend-selects">
            <label className="f-field">
              <span className="f-label">Workout split</span>
              <select className="f-select" value={form.split} onChange={(e) => set({ split: e.target.value })}>
                {Object.entries(SPLITS).map(([id, s]) => (
                  <option key={id} value={id}>
                    {s.label}
                  </option>
                ))}
              </select>
            </label>
            <label className="f-field">
              <span className="f-label">Days per week</span>
              <select className="f-select" value={form.days} onChange={(e) => set({ days: Number(e.target.value) })}>
                {SPLITS[form.split].days.map((n) => (
                  <option key={n} value={n}>
                    {n}
                  </option>
                ))}
              </select>
            </label>
          </div>

          <button type="submit" className="f-btn f-btn--primary">
            {plan ? "Suggest again" : "Suggest a plan"}
          </button>
        </form>

        {plan ? (
          <>
            <section className="f-panel recommend-why" aria-labelledby="recommend-why">
              <h2 id="recommend-why">Why this plan fits {plan.form.goal === "growth" ? "muscle growth" : "strength"}</h2>
              <ul>
                {REASONS[plan.form.goal].map((r) => (
                  <li key={r.text}>
                    {r.text}{" "}
                    <a href={SOURCES[r.source].url} target="_blank" rel="noreferrer">
                      {SOURCES[r.source].label}
                    </a>
                  </li>
                ))}
              </ul>
              <p className="f-hint">
                Rest times and exercise choices are practical starting points. This is general guidance for healthy
                adults, not medical advice.
              </p>
              {plan.notes.map((note) => (
                <p key={note} className="recommend-note">
                  {note}
                </p>
              ))}
              <p className="recommend-totals">
                <strong>Weekly sets:</strong>{" "}
                {MUSCLES.filter((m) => totals[m.id])
                  .map((m) => `${m.label} ${totals[m.id]}`)
                  .join(" · ")}
              </p>
            </section>

            <div className="recommend-days">
              {plan.days.map((day, dayIndex) => (
                <section key={dayIndex} className="f-panel recommend-day" aria-label={`${day.day} workout`}>
                  <header>
                    <h2 className="f-display">{day.title}</h2>
                    <select
                      className="f-select"
                      aria-label={`Weekday for ${day.title} session ${dayIndex + 1}`}
                      value={day.day}
                      onChange={(e) => updateDay(dayIndex, (d) => ({ ...d, day: e.target.value }))}
                    >
                      {PLAN_DAY_ORDER.map((d) => (
                        <option key={d} disabled={d !== day.day && plan.days.some((other) => other.day === d)}>
                          {d}
                        </option>
                      ))}
                    </select>
                  </header>

                  {day.exercises.map((exercise) => {
                    const taken = new Set(day.exercises.map((e) => e.name));
                    const photo = byName.get(nameKey(exercise.name))?.image;
                    return (
                      <article
                        key={exercise.id}
                        className={`recommend-exercise ${exercise.picked ? "" : "recommend-exercise--off"}`}
                      >
                        <div className="recommend-exercise-head">
                          <input
                            type="checkbox"
                            checked={exercise.picked}
                            aria-label={`Keep ${exercise.name} on ${day.day}`}
                            onChange={(e) => updateExercise(dayIndex, exercise.id, { picked: e.target.checked })}
                          />
                          {photo ? <img src={photo} alt="" loading="lazy" /> : null}
                          <select
                            className="f-select"
                            aria-label={`Swap ${exercise.name} on ${day.day}`}
                            value={exercise.name}
                            onChange={(e) =>
                              updateExercise(dayIndex, exercise.id, swapExercise(plan.form.goal, exercise, e.target.value))
                            }
                          >
                            {POOL[exercise.muscle].map((option) => (
                              <option
                                key={option.name}
                                disabled={option.name !== exercise.name && taken.has(option.name)}
                              >
                                {option.name}
                              </option>
                            ))}
                          </select>
                        </div>
                        <TargetFields
                          name={`${exercise.name} on ${day.day}`}
                          target={exercise}
                          onChange={(next) => updateExercise(dayIndex, exercise.id, next)}
                        />
                        <p className="recommend-progress">{exercise.progression}</p>
                      </article>
                    );
                  })}
                </section>
              ))}
            </div>

            <div className="recommend-actions">
              <p className="f-hint">
                Next you can add your own exercises, then save. Saving replaces your current weekly schedule.
              </p>
              <button
                type="button"
                className="f-btn f-btn--primary"
                disabled={!anyPicked}
                onClick={() => navigate("/doublecheck", { state: toEditorState(plan) })}
              >
                Review and save
              </button>
            </div>
          </>
        ) : null}
      </main>
    </div>
  );
}

export default RecommendWorkout;
