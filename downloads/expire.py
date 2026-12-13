import sqlite3
import time
from pathlib import Path

db = Path('/var/lib/ecowitt-testers/volunteers.sqlite')
if db.is_file():
    with sqlite3.connect(db) as conn:
        now = int(time.time())
        conn.execute('DELETE FROM volunteers WHERE registered<=?', (now-90*86400,))
        conn.execute('DELETE FROM requests WHERE created<=?', (now-30*86400,))
