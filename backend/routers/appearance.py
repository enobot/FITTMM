from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Request
from fastapi.responses import JSONResponse
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

import core.schemas as schemas
from core.database import get_db, User, UserAppearance
from core.security import get_current_user

router = APIRouter()

MAX_BYTES = 64 * 1024
DEFAULT_ID = "fittmm-default"


async def limit_size(request: Request):
    if len(await request.body()) > MAX_BYTES:
        raise HTTPException(status_code=413, detail="Appearance settings are too large")


def _time(stamp: str) -> datetime:
    return datetime.fromisoformat(stamp.replace("Z", "+00:00"))


def _empty_document(reset_at: str) -> dict:
    return {
        "schemaVersion": 1,
        "mode": "system",
        "activePaletteId": DEFAULT_ID,
        "settingsUpdatedAt": reset_at,
        "palettes": [],
        "deletedPalettes": [],
        "resetAt": reset_at,
    }


def _apply_reset(document: dict, reset_at: str | None) -> dict:
    """Only the server decides when data was removed. Anything a device still
    holds from before that moment is dropped, so it can't come back."""
    document.pop("resetAt", None)
    if not reset_at:
        return document
    since = _time(reset_at)
    document["resetAt"] = reset_at
    document["palettes"] = [p for p in document["palettes"] if _time(p["updatedAt"]) > since]
    document["deletedPalettes"] = [d for d in document["deletedPalettes"] if _time(d["deletedAt"]) > since]
    if _time(document["settingsUpdatedAt"]) <= since:
        document.update(mode="system", activePaletteId=DEFAULT_ID, settingsUpdatedAt=reset_at)
    return document


def reset_appearance(db: Session, user_id: int):
    """For "Remove my data". I keep the row so other devices learn about the reset.
    The caller commits."""
    reset_at = datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")
    row = db.get(UserAppearance, user_id)
    if row is None:
        db.add(UserAppearance(userid=user_id, revision=1, document=_empty_document(reset_at)))
        return
    row.document = _empty_document(reset_at)
    row.revision += 1
    row.updated_at = datetime.now(timezone.utc)


def _stored(db: Session, user_id: int) -> dict:
    row = db.query(UserAppearance).filter(UserAppearance.userid == user_id).first()
    if row is None:
        return {"revision": 0, "document": None}
    return {"revision": row.revision, "document": row.document}


def _conflict(db: Session, user_id: int):
    db.rollback()
    body = {"detail": "Your appearance settings changed on another device.", **_stored(db, user_id)}
    return JSONResponse(status_code=409, content=body)


@router.get("")
def get_appearance(db: Session = Depends(get_db), current_user: User = Depends(get_current_user)):
    return _stored(db, current_user.id)


@router.put("", dependencies=[Depends(limit_size)])
def save_appearance(
    data: schemas.AppearanceSave,
    db: Session = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    user_id = current_user.id
    stored = _stored(db, user_id)
    if data.baseRevision != stored["revision"]:
        return _conflict(db, user_id)

    document = data.document.model_dump(mode="json")
    document = _apply_reset(document, (stored["document"] or {}).get("resetAt"))
    revision = data.baseRevision + 1

    if data.baseRevision == 0:
        db.add(UserAppearance(userid=user_id, revision=revision, document=document))
        try:
            db.commit()
        except IntegrityError:  # another device saved first
            return _conflict(db, user_id)
    else:
        # The revision is part of the WHERE, so two saves at once can't both win
        changed = (
            db.query(UserAppearance)
            .filter(UserAppearance.userid == user_id, UserAppearance.revision == data.baseRevision)
            .update(
                {"revision": revision, "document": document, "updated_at": datetime.now(timezone.utc)},
                synchronize_session=False,
            )
        )
        if not changed:
            return _conflict(db, user_id)
        db.commit()
    return {"revision": revision, "document": document}
