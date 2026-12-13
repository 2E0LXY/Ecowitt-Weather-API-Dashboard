"""Run over SSH only. Output contains personal data."""
import argparse
import sqlite3
from datetime import datetime, timezone

parser = argparse.ArgumentParser()
parser.add_argument('list', choices=['volunteers','requests','counts'])
mode = parser.parse_args().list
with sqlite3.connect("file:/var/lib/ecowitt-testers/volunteers.sqlite?mode=ro",uri=True) as db:
    if mode=='counts':
        print('Volunteers:',db.execute('SELECT count(*) FROM volunteers').fetchone()[0])
        print('Privacy requests:',db.execute('SELECT count(*) FROM requests').fetchone()[0])
    else:
        query = ('SELECT registered,email,policy FROM volunteers ORDER BY registered'
                 if mode=='volunteers' else 'SELECT created,email,purpose FROM requests ORDER BY created')
        for stamp,email,kind in db.execute(query):
            print(datetime.fromtimestamp(stamp,timezone.utc).isoformat(),email,kind,sep='\t')
