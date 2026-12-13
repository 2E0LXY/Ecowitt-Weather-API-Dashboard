import sqlite3
import unittest
from downloads.invites import process


class Invitations(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(':memory:')
        self.addCleanup(self.db.close)
        self.db.execute('CREATE TABLE volunteers(email TEXT PRIMARY KEY, registered INTEGER, removal TEXT, policy TEXT)')
        self.db.execute('CREATE TABLE requests(email TEXT,purpose TEXT)')
        self.now=10000000
        self.links=['https://groups.google.com/g/test-weather','https://play.google.com/apps/testing/uk.e2e0lxy.ecowittdashboard']
        self.db.execute("INSERT INTO volunteers VALUES('test@example.invalid',?,'abc','2026-12-13')",(self.now,))
        self.db.commit()

    def call(self,action,*args):
        with self.db:
            return process(self.db,action,args,self.now)

    def test_hold_then_send_once(self):
        self.assertEqual(self.call('claim')['state'],'paused')
        self.call('enable',*self.links)
        ticket=self.call('claim')['ticket']
        self.assertTrue(self.call('check',ticket)['valid'])
        self.assertEqual(self.call('claim')['waiting'],0)
        self.assertTrue(self.call('sent',ticket)['recorded'])
        self.assertFalse(self.call('check',ticket)['valid'])
        self.assertEqual(self.call('claim')['sent'],1)

    def test_cancel(self):
        self.call('enable',*self.links)
        ticket=self.call('claim')['ticket']
        self.db.execute('DELETE FROM volunteers')
        self.db.commit()
        self.assertFalse(self.call('check',ticket)['valid'])
        self.assertEqual(self.db.execute('SELECT count(*) FROM invites').fetchone()[0],0)

    def test_expiry_and_invalid_link(self):
        with self.assertRaises(ValueError):
            self.call('enable',self.links[0],self.links[1]+'.other')
        self.call('enable',*self.links)
        self.now+=90*86400
        self.assertEqual(self.call('claim')['waiting'],0)

    def test_delete_request(self):
        self.call('enable',*self.links)
        self.db.execute("INSERT INTO requests VALUES('test@example.invalid','Deletion')")
        self.db.commit()
        self.assertEqual(self.call('claim')['waiting'],0)
