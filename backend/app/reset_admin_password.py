"""Owner-controlled recovery through deployment secrets, never a public route."""
import json
import os
import re

from sqlalchemy import delete, func, select

from .ledger import audit
from .models import AuditLog, SessionLocal, SessionToken, User
from .security import hash_password
from .password_policy import MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH

ACTION = 'Administrator password reset'


def reset_admin_password(email, password, request_id, factory=SessionLocal):
    email = email.strip().lower()
    if not email or '@' not in email:
        raise ValueError('Set ADMIN_EMAIL to the administrator email to recover')
    if not password or not MIN_PASSWORD_LENGTH <= len(password) <= MAX_PASSWORD_LENGTH:
        raise ValueError(f'Set ADMIN_PASSWORD to a new password between {MIN_PASSWORD_LENGTH} and {MAX_PASSWORD_LENGTH} characters')
    if not re.fullmatch(r'[A-Za-z0-9._-]{8,80}', request_id):
        raise ValueError('Use an ADMIN_PASSWORD_RESET_ID of 8-80 letters, digits, dots, hyphens or underscores')

    with factory.begin() as db:
        matches = list(db.scalars(select(User).where(
            func.lower(func.trim(User.email)) == email, User.role == 'admin').with_for_update()))
        if len(matches) != 1:
            raise ValueError('No unique administrator matches ADMIN_EMAIL. Verify the database and administrator email.')
        user = matches[0]
        if db.scalar(select(User.id).where(User.email == email, User.id != user.id)):
            raise ValueError('Administrator email normalization conflicts with another account; review it in the database')
        previous = db.scalars(select(AuditLog).where(AuditLog.action == ACTION, AuditLog.entity_id == user.id))
        if any(json.loads(entry.detail).get('request_id') == request_id for entry in previous):
            return False  # A repeated build must not reset the password or sign the user out again.

        user.email = email
        user.password_hash = hash_password(password)
        revoked = db.execute(delete(SessionToken).where(SessionToken.user_id == user.id)).rowcount
        audit(db, user, ACTION, user.id, {'request_id': request_id, 'sessions_revoked': revoked,
                                        'method': 'deployment_environment'})
        return True


def apply_requested_password_reset():
    request_id = os.getenv('ADMIN_PASSWORD_RESET_ID', '')
    if not request_id:
        return False
    changed = reset_admin_password(os.getenv('ADMIN_EMAIL', ''), os.getenv('ADMIN_PASSWORD', ''), request_id)
    print('Administrator password reset applied; previous sessions revoked.' if changed
          else 'Administrator password reset was already applied; account left unchanged.')
    return changed


if __name__ == '__main__':
    if not os.getenv('ADMIN_PASSWORD_RESET_ID'):
        raise SystemExit('Set ADMIN_PASSWORD_RESET_ID, ADMIN_EMAIL and ADMIN_PASSWORD privately before running recovery')
    apply_requested_password_reset()
