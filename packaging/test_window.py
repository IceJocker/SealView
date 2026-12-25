"""Run on a Windows desktop; exercises the update UI against temporary data."""
import json
import os
import sys
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'GovReader'))
import reader
import updates
from reportlab.pdfgen.canvas import Canvas


class WindowTests(unittest.TestCase):
    def pump(self,ready):
        deadline=time.monotonic()+15
        while not ready():
            self.app.update()
            if time.monotonic()>deadline:
                self.fail('Window did not finish')

    def test_notifications_offline_and_switching_documents(self):
        with tempfile.TemporaryDirectory() as folder, patch.object(updates,'CACHE',Path(folder)), \
            patch.object(reader.messagebox,'askyesno',return_value=False) as prompt, \
            patch.object(reader.messagebox,'showinfo'),patch.object(updates,'get') as fetch:
            def response(url,*args):
                if url==updates.API:
                    return json.dumps({'tag_name':'v1.12.0'}).encode()
                raise OSError('offline')
            fetch.side_effect=response
            self.app=app=reader.Reader()
            try:
                self.pump(lambda:prompt.called)
                self.assertIn('v1.12.0',app.feed['text'])
                self.assertEqual(prompt.call_count,1)
                app.online.set(False)
                fetch.reset_mock()
                app.refresh()
                self.assertEqual(prompt.call_count,1)
                a,b=Path(folder)/'One.pdf',Path(folder)/'Two.pdf'
                for f in (a,b):
                    pdf=Canvas(str(f))
                    pdf.drawString(100,100,f.name)
                    pdf.save()
                app.open_pdf(a)
                app.open_pdf(b)
                self.pump(lambda: app.save_button['state']=='normal')
                self.assertEqual(app.source,b)
                self.assertIn('Unsigned PDF',app.status['text'])
                fetch.assert_not_called()
                app.clear()
                self.assertFalse(app.can_save_marked)
                app.update_options()
                app.update()
                self.assertTrue(any(isinstance(c,reader.tk.Toplevel) for c in app.winfo_children()))
            finally:
                app.exit_app()


if __name__=='__main__':
    unittest.main()
