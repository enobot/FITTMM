"""Saved appearance settings, one row per account

Revision ID: f2c8d5b0a7e4
Revises: e1b7c4a9d6f3
Create Date: 2026-12-10

"""

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


revision: str = "f2c8d5b0a7e4"
down_revision: Union[str, Sequence[str], None] = "e1b7c4a9d6f3"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def table_exists():
    return sa.inspect(op.get_bind()).has_table("user_appearance")


def upgrade() -> None:
    # A database made by the app's startup create_all() already has it
    if table_exists():
        return
    op.create_table(
        "user_appearance",
        sa.Column("userid", sa.Integer(), sa.ForeignKey("users.id"), primary_key=True),
        sa.Column("revision", sa.Integer(), nullable=False),
        sa.Column("document", sa.JSON(), nullable=False),
        sa.Column("updated_at", sa.DateTime(), nullable=False),
    )


def downgrade() -> None:
    if table_exists():
        op.drop_table("user_appearance")
