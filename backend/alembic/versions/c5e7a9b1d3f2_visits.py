"""Visit counts for the website and the Android app

Revision ID: c5e7a9b1d3f2
Revises: a7c3e5f9b2d1
Create Date: 2026-12-07

"""

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


revision: str = "c5e7a9b1d3f2"
down_revision: Union[str, Sequence[str], None] = "a7c3e5f9b2d1"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    # The app's startup create_all() may already have made the table
    insp = sa.inspect(op.get_bind())
    if "visits" in insp.get_table_names():
        return
    op.create_table(
        "visits",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("platform", sa.String(length=10), nullable=False),
        sa.Column("visitor", sa.String(length=64), nullable=False),
        sa.Column("day", sa.Date(), nullable=False),
        sa.Column("userid", sa.Integer(), nullable=True),
        sa.ForeignKeyConstraint(["userid"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("platform", "visitor", "day", name="uq_visits_platform_visitor_day"),
    )
    op.create_index("ix_visits_day", "visits", ["day"], unique=False)
    op.create_index("ix_visits_userid", "visits", ["userid"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_visits_userid", table_name="visits")
    op.drop_index("ix_visits_day", table_name="visits")
    op.drop_table("visits")
