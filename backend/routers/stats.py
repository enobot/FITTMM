"""
Visitor counts for the website and the Android app.

Each app makes a random ID for itself the first time it opens (kept in the
browser or on the phone) and sends it here at most once a day. I store a hash
of that ID, which app it came from, the day, and the account if someone is
signed in. No names, emails or IP addresses go into this table.
"""
import hashlib
from datetime import date, datetime, timedelta, timezone
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Query, Response
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field
from sqlalchemy import func
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from config import settings
from core.database import get_db, User, Visit
from core.security import get_current_user

router = APIRouter()

PLATFORMS = ("web", "android")


class VisitIn(BaseModel):
    platform: Literal["web", "android"]
    # A UUID from the app. Only letters, digits and dashes, so nothing else fits in.
    visitor_id: str = Field(min_length=16, max_length=64, pattern=r"^[A-Za-z0-9-]+$")


def utc_today() -> date:
    return datetime.now(timezone.utc).date()


def hashed(visitor_id: str) -> str:
    return hashlib.sha256(visitor_id.encode("utf-8")).hexdigest()


optional_bearer = HTTPBearer(auto_error=False)


def optional_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(optional_bearer),
    db: Session = Depends(get_db),
) -> User | None:
    """The signed-in user if the token checks out. A visit still counts without one."""
    if credentials is None:
        return None
    try:
        return get_current_user(credentials, db)
    except HTTPException:
        return None


@router.post("/visit", status_code=204)
def record_visit(
    visit: VisitIn,
    db: Session = Depends(get_db),
    user: User | None = Depends(optional_user),
):
    """Counts one visit per visitor, per app, per day. A repeat on the same day
    changes nothing, except tying the visit to the account once they sign in."""
    day = utc_today()
    visitor = hashed(visit.visitor_id)
    row = db.query(Visit).filter_by(platform=visit.platform, visitor=visitor, day=day).first()
    if row is None:
        db.add(Visit(platform=visit.platform, visitor=visitor, day=day,
                     userid=user.id if user else None))
        try:
            db.commit()
        except IntegrityError:
            # Two pings raced and the other one already counted this visit
            db.rollback()
    elif user is not None and row.userid is None:
        row.userid = user.id
        db.commit()
    return Response(status_code=204)


def is_stats_admin(user: User) -> bool:
    allowed = {email.strip().lower() for email in settings.STATS_ADMIN_EMAILS.split(",") if email.strip()}
    # Only Firebase accounts qualify, since Firebase has confirmed who owns the email
    return bool(user.firebase_uid) and (user.email or "").lower() in allowed


def _per_platform(rows) -> dict:
    counts = {platform: 0 for platform in PLATFORMS}
    for platform, count in rows:
        if platform in counts:
            counts[platform] = count
    return counts


@router.get("/visits")
def visit_counts(
    days: int = Query(30, ge=1, le=366),
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Visitors per app: today, the last 7 and 30 days, everything kept, and a
    day-by-day list for the chart. Only the emails in STATS_ADMIN_EMAILS can see it."""
    if not is_stats_admin(current_user):
        raise HTTPException(status_code=403, detail="Only the site owner can see visitor counts.")

    today = utc_today()

    def visitors(since: date | None = None, accounts: bool = False) -> dict:
        counted = Visit.userid if accounts else Visit.visitor
        query = db.query(Visit.platform, func.count(func.distinct(counted)))
        if since is not None:
            query = query.filter(Visit.day >= since)
        return _per_platform(query.group_by(Visit.platform).all())

    windows = {
        "today": visitors(today),
        "last_7_days": visitors(today - timedelta(days=6)),
        "last_30_days": visitors(today - timedelta(days=29)),
        "all_time": visitors(),
        "signed_in_last_30_days": visitors(today - timedelta(days=29), accounts=True),
    }
    totals = {platform: {name: counts[platform] for name, counts in windows.items()}
              for platform in PLATFORMS}

    start = today - timedelta(days=days - 1)
    byDay = {}
    rows = (
        db.query(Visit.day, Visit.platform, func.count(func.distinct(Visit.visitor)))
        .filter(Visit.day >= start)
        .group_by(Visit.day, Visit.platform)
        .all()
    )
    for day, platform, count in rows:
        byDay.setdefault(day, {})[platform] = count
    daily = []
    for offset in range(days):
        day = start + timedelta(days=offset)
        counts = byDay.get(day, {})
        daily.append({"day": day.isoformat(), **{p: counts.get(p, 0) for p in PLATFORMS}})

    return {
        "today": today.isoformat(),
        "accounts": db.query(func.count(User.id)).scalar(),
        "platforms": totals,
        "daily": daily,
    }


def prune_old_visits(db: Session) -> int:
    """Deletes visits older than VISIT_RETENTION_DAYS. Runs when the API starts."""
    cutoff = utc_today() - timedelta(days=settings.VISIT_RETENTION_DAYS)
    removed = db.query(Visit).filter(Visit.day < cutoff).delete(synchronize_session=False)
    db.commit()
    return removed
