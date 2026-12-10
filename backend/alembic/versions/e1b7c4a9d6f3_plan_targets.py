"""Rep range, rest time and progression for each planned exercise

Revision ID: e1b7c4a9d6f3
Revises: c5e7a9b1d3f2
Create Date: 2026-12-10

"""

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


revision: str = "e1b7c4a9d6f3"
down_revision: Union[str, Sequence[str], None] = "c5e7a9b1d3f2"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


COLUMNS = (
    ("reps_max", sa.Integer()),
    ("rest_seconds", sa.Integer()),
    ("progression", sa.String(length=250)),
)


def existing_columns():
    return {c["name"] for c in sa.inspect(op.get_bind()).get_columns("workout_exercises")}


def upgrade() -> None:
    # A database made by the app's startup create_all() already has them
    have = existing_columns()
    for name, type_ in COLUMNS:
        if name not in have:
            op.add_column("workout_exercises", sa.Column(name, type_, nullable=True))


def downgrade() -> None:
    have = existing_columns()
    for name, _ in COLUMNS:
        if name in have:
            op.drop_column("workout_exercises", name)
