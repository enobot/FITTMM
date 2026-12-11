import logging
import os
from dotenv import load_dotenv
from datetime import datetime, timezone
from sqlalchemy import (
    create_engine,
    Column,
    Integer,
    Float,
    String,
    ForeignKey,
    Date,
    DateTime,
    JSON,
    UniqueConstraint,
    inspect,
    text,
)
from sqlalchemy.orm import sessionmaker, declarative_base, relationship

logger = logging.getLogger(__name__)

EXERCISES_USERID_FK_NAME = "fk_exercises_userid_users"

load_dotenv()


def sqlalchemy_database_url(raw_url):
    # MySQL hosts like Aiven show the address as
    # mysql://user:password@host:port/defaultdb?ssl-mode=REQUIRED
    # SQLAlchemy needs to be told which driver to use, and mysql-connector doesn't
    # understand "ssl-mode" (it already uses an encrypted connection when the server
    # offers one). I fix both here so I can paste the address exactly as it's shown.
    if not raw_url:
        return raw_url
    url = raw_url.strip()
    if url.startswith("mysql://"):
        url = "mysql+mysqlconnector://" + url[len("mysql://"):]
    if "?" in url:
        address, query = url.split("?", 1)
        keptOptions = []
        for option in query.split("&"):
            if option and not option.lower().startswith("ssl-mode="):
                keptOptions.append(option)
        url = address
        if keptOptions:
            url += "?" + "&".join(keptOptions)
    return url


DATABASE_URL = sqlalchemy_database_url(os.getenv("DATABASE_URL"))

# Create the engine and base class (pre_ping avoids hung queries on stale MySQL connections)
engine = create_engine(DATABASE_URL, pool_pre_ping=True, pool_recycle=3600)
SessionLocal = sessionmaker(autocommit=False, bind=engine)
Base = declarative_base()

# --------------- User Table ---------------
class User(Base):
    __tablename__ = 'users'
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    fname = Column(String(50), nullable=False)
    lname = Column(String(50), nullable=False)
    email = Column(String(255), unique=True, index=True, nullable=False)
    # Null for accounts that sign in through Firebase (Google, Apple, email link)
    password_hash = Column(String(100), nullable=True)
    firebase_uid = Column(String(128), unique=True, index=True, nullable=True)
    date_of_birth = Column(Date, nullable=True)
    gender = Column(String(50))
    weight = Column(Float)          # pounds
    height = Column(Float)          # inches
    goal_weight = Column(Float)     # pounds
    unit_system = Column(String(10), nullable=False, default="imperial")  # "imperial" | "metric"

    plan = relationship("WorkoutPlan")
    weights = relationship(
        "WeightEntry", back_populates="user", cascade="all, delete-orphan"
    )


# One appearance document per account. I keep the whole thing as JSON because the
# website, export and the Android app all use the same format.
class UserAppearance(Base):
    __tablename__ = "user_appearance"
    userid = Column(ForeignKey("users.id"), primary_key=True)
    revision = Column(Integer, nullable=False)      # goes up on every save
    document = Column(JSON, nullable=False)
    updated_at = Column(
        DateTime, nullable=False, default=lambda: datetime.now(timezone.utc)
    )


# Body weight history, newest last. users.weight mirrors the latest entry.
class WeightEntry(Base):
    __tablename__ = "weight_entries"
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    userid = Column(ForeignKey("users.id"), index=True, nullable=False)
    weight = Column(Float, nullable=False)      # pounds
    recorded_on = Column(Date, nullable=False)
    created_at = Column(
        DateTime, nullable=False, default=lambda: datetime.now(timezone.utc)
    )

    user = relationship("User", back_populates="weights")

# --------------- Workout Tables ---------------
class WorkoutPlan(Base):
    __tablename__ = 'workout_plans'
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    userid = Column(ForeignKey("users.id"), index=True)
    name = Column(String(50), nullable=False)
    description = Column(String(250))

    workouts = relationship(
        "Workout", back_populates="plan", cascade="all, delete-orphan"
    )

class Workout(Base):
    __tablename__ = 'workouts'
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    planid = Column(ForeignKey("workout_plans.id"), index=True)
    name = Column(String(50), nullable=False)
    description = Column(String(250))

    plan = relationship("WorkoutPlan", back_populates="workouts")
    workout_exercises = relationship(
        "WorkoutExercise",
        back_populates="workout",
        cascade="all, delete-orphan",
        order_by="WorkoutExercise.id",  # the order they were saved in
    )

class Exercise(Base):
    """Rows reference workouts via ``workout_exercises.exerciseid`` → ``exercises.id``."""

    __tablename__ = "exercises"
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    userid = Column(Integer, ForeignKey("users.id"), nullable=True)         # Null for global exercises
    name = Column(String(100), nullable=False)
    description = Column(String(250))
    image = Column(String(500))
    body_part = Column(String(50), nullable=True)

    # Library fields, filled for exercises seeded from data/exercise_library.json
    slug = Column(String(100), unique=True, index=True, nullable=True)
    category = Column(String(50))
    equipment = Column(String(50))
    level = Column(String(20))
    force = Column(String(20))
    mechanic = Column(String(20))
    primary_muscles = Column(JSON)
    secondary_muscles = Column(JSON)
    instructions = Column(JSON)
    images = Column(JSON)           # paths relative to EXERCISE_IMAGE_BASE_URL, or full URLs


# Join table to reuse exercises between workouts
class WorkoutExercise(Base):
    """Assignment of an exercise from the ``exercises`` catalog to a workout."""

    __tablename__ = "workout_exercises"
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    workoutid = Column(ForeignKey("workouts.id"), index=True)
    exerciseid = Column(ForeignKey("exercises.id"), index=True)
    # "sets" is reserved in MySQL; explicit name + quote so SQL emits `sets`.
    sets = Column("sets", Integer, nullable=True, quote=True)
    reps = Column(Integer, nullable=True)
    reps_max = Column(Integer, nullable=True)         # top of the rep range
    rest_seconds = Column(Integer, nullable=True)
    progression = Column(String(250), nullable=True)
    weight = Column(Float, nullable=True)
    duration = Column(Float, nullable=True)
    day_of_week = Column(Integer)       # 0 - 6 int representing days of the week, Sun = 0, Mon = 1... Sat = 6

    workout = relationship("Workout", back_populates="workout_exercises")
    exercise = relationship("Exercise")

# Track user progress of workouts
class WorkoutSession(Base):
    __tablename__ = "workout_sessions"
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    userid = Column(ForeignKey("users.id"), index=True, nullable=False)
    logged_at = Column(
        DateTime,
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    payload = Column(JSON, nullable=False)


# Cached YouTube search results so repeat lookups don't spend API quota
class VideoCache(Base):
    __tablename__ = "video_cache"
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    query = Column(String(200), unique=True, index=True, nullable=False)
    fetched_at = Column(DateTime, nullable=False)
    results = Column(JSON, nullable=False)


# Visitor counts for the website and the Android app. One row per visitor, per
# app, per day is enough to count daily and monthly visitors. The visitor is a
# hash of a random ID the app makes for itself, so it isn't a name, email or IP.
class Visit(Base):
    __tablename__ = "visits"
    id = Column(Integer, primary_key=True, autoincrement=True)
    platform = Column(String(10), nullable=False)      # "web" | "android"
    visitor = Column(String(64), nullable=False)       # SHA-256 of the app's random ID
    day = Column(Date, nullable=False, index=True)     # UTC day
    userid = Column(ForeignKey("users.id"), index=True, nullable=True)   # set when signed in
    __table_args__ = (UniqueConstraint("platform", "visitor", "day", name="uq_visits_platform_visitor_day"),)


class UserProgress(Base):
    __tablename__ = 'user_progress'
    id = Column(Integer, primary_key=True, index=True, autoincrement=True)
    userid = Column(ForeignKey("users.id"), index=True)
    workoutid = Column(ForeignKey("workouts.id"), index=True)
    exerciseid = Column(ForeignKey("exercises.id"), index=True)
    sets_completed = Column(Integer)
    reps_completed = Column(Integer)
    weight = Column(Float)
    duration = Column(Float)
    date_start = Column(Date)
    date_end = Column(Date)

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def ensure_missing_tables(engine):
    """Create ORM tables if absent (e.g. workout_exercises missing after partial DB setup).

    Prefer `alembic upgrade head` long-term; this auto-heals common drift.
    """
    if not DATABASE_URL:
        return
    try:
        Base.metadata.create_all(bind=engine, checkfirst=True)
    except Exception as exc:
        logger.warning("ensure_missing_tables: %s", exc)


def ensure_exercises_schema(engine):
    """Ensure ``exercises`` exists, then add ORM columns if missing (Alembic drift)."""
    if not DATABASE_URL:
        return
    try:
        insp = inspect(engine)
        if "exercises" not in insp.get_table_names():
            Exercise.__table__.create(bind=engine, checkfirst=True)
            insp = inspect(engine)
        if "exercises" not in insp.get_table_names():
            logger.warning("ensure_exercises_schema: exercises table still missing after create")
            return
        cols = {c["name"] for c in insp.get_columns("exercises")}
    except Exception as exc:
        logger.warning("ensure_exercises_schema: inspect/create failed: %s", exc)
        return

    try:
        with engine.begin() as conn:
            if "userid" not in cols:
                conn.execute(text("ALTER TABLE exercises ADD COLUMN userid INT NULL"))
                conn.execute(
                    text(
                        "ALTER TABLE exercises ADD CONSTRAINT "
                        + EXERCISES_USERID_FK_NAME
                        + " FOREIGN KEY (userid) REFERENCES users(id)"
                    )
                )
            if "image" not in cols:
                conn.execute(
                    text("ALTER TABLE exercises ADD COLUMN image VARCHAR(500) NULL")
                )
            if "body_part" not in cols:
                conn.execute(
                    text("ALTER TABLE exercises ADD COLUMN body_part VARCHAR(50) NULL")
                )
    except Exception as exc:
        logger.warning("ensure_exercises_schema: ALTER failed: %s", exc)