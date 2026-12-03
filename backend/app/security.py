import hashlib
import hmac
import secrets
from datetime import timedelta
from .models import SessionToken, now


def hash_password(password):
    salt = secrets.token_hex(16)
    digest = hashlib.scrypt(password.encode(), salt=salt.encode(), n=16384, r=8, p=1).hex()
    return f'scrypt${salt}${digest}'


def verify_password(password, stored):
    try:
        _, salt, digest = stored.split('$')
        actual = hashlib.scrypt(password.encode(), salt=salt.encode(), n=16384, r=8, p=1).hex()
        return hmac.compare_digest(digest, actual)
    except (ValueError, TypeError):
        return False


def token_hash(token):
    return hashlib.sha256(token.encode()).hexdigest()


def new_session(db, user_id):
    access, refresh = secrets.token_urlsafe(48), secrets.token_urlsafe(48)
    session = SessionToken(user_id=user_id, token_hash=token_hash(access), refresh_hash=token_hash(refresh),
                           expires_at=now() + timedelta(minutes=30), refresh_expires_at=now() + timedelta(days=14))
    db.add(session)
    return access, refresh
