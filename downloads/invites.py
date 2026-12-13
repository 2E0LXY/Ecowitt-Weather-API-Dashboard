"""Private CLI for the Ecowitt closed-test invitation queue."""
import argparse
import json
import re
import secrets
import sqlite3
import time
from pathlib import Path

DB = Path('/var/lib/ecowitt-testers/volunteers.sqlite')
GROUP = r'https://groups\.google\.com/g/[a-z0-9][a-z0-9_.-]{1,100}/?'
PLAY = r'https://play\.google\.com/apps/testing/uk\.e2e0lxy\.ecowittdashboard/?'
EMAIL = r'[a-z0-9_+%-][a-z0-9._+%-]{0,63}@[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,63}'


def process(db, action, args, now):
    db.execute('BEGIN IMMEDIATE')
    db.execute('CREATE TABLE IF NOT EXISTS invite_config (id INTEGER PRIMARY KEY, group_url TEXT, play_url TEXT)')
    db.execute('''CREATE TABLE IF NOT EXISTS invites (
        registration TEXT PRIMARY KEY, ticket TEXT UNIQUE, claimed INTEGER, sent INTEGER)''')
    db.execute('''CREATE TRIGGER IF NOT EXISTS cancel_invite AFTER DELETE ON volunteers
        BEGIN DELETE FROM invites WHERE registration=OLD.removal; END''')
    if action == 'enable':
        if len(args)!=2 or not re.fullmatch(GROUP,args[0]) or not re.fullmatch(PLAY,args[1]):
            raise ValueError("Expected a Google Group URL and the Ecowitt web opt-in URL")
        db.execute('INSERT OR REPLACE INTO invite_config VALUES(1,?,?)',args)
    if action == 'pause':
        db.execute('DELETE FROM invite_config')
    links = db.execute('SELECT group_url,play_url FROM invite_config WHERE id=1').fetchone()
    if links and not (re.fullmatch(GROUP,links[0]) and re.fullmatch(PLAY,links[1])):
        raise ValueError("Invalid invitation configuration")
    if action == 'sent':
        changed=db.execute('UPDATE invites SET sent=? WHERE ticket=? AND sent IS NULL',(now,args[0]))
        return {'recorded':bool(changed.rowcount)}
    eligible = """ FROM volunteers v WHERE v.registered>? AND v.policy='2026-12-13'
        AND NOT EXISTS (SELECT 1 FROM requests r WHERE r.email=v.email AND r.purpose='Deletion')"""
    cutoff=now-90*86400
    pending=eligible+' AND NOT EXISTS (SELECT 1 FROM invites i WHERE i.registration=v.removal)'
    if action == 'check' and links:
        found=db.execute('SELECT 1'+eligible+''' AND EXISTS (SELECT 1 FROM invites i
            WHERE i.registration=v.removal AND i.ticket=? AND i.sent IS NULL AND i.claimed>?)''',
            (cutoff,args[0],now-600)).fetchone()
        return {'valid':bool(found)}
    if action=='claim' and links:
        if db.execute('SELECT count(*) FROM invites WHERE claimed>?',(now-86400,)).fetchone()[0]>=50:
            return {'state':'daily-limit'}
        row=db.execute('SELECT v.email,v.removal'+pending+' ORDER BY v.registered LIMIT 1',(cutoff,)).fetchone()
        if row:
            email,reg=row
            if not re.fullmatch(EMAIL,email) or '..' in email or len(email)>254:
                raise ValueError('Invalid recipient')
            ticket=secrets.token_hex(16)
            db.execute('INSERT INTO invites VALUES(?,?,?,NULL)',(reg,ticket,now))
            return dict(state='claimed',ticket=ticket,email=email,group=links[0],play=links[1])
    return dict(state='ready' if links else 'paused',
                waiting=db.execute('SELECT count(*)'+pending,(cutoff,)).fetchone()[0],
                review=db.execute('SELECT count(*) FROM invites WHERE sent IS NULL AND claimed<=?',(now-600,)).fetchone()[0],
                sent=db.execute('SELECT count(*) FROM invites WHERE sent IS NOT NULL').fetchone()[0])


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('action',choices=['status','enable','pause','claim','check','sent'])
    parser.add_argument('args',nargs='*')
    cmd=parser.parse_args()
    with sqlite3.connect(DB.as_uri()+'?mode=rw',uri=True,timeout=5) as conn:
        result=process(conn,cmd.action,cmd.args,int(time.time()))
    print(json.dumps(result))
