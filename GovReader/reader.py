import ctypes as ct
from io import BytesIO
import sys
import webbrowser
from concurrent.futures import ThreadPoolExecutor, wait
import tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox, simpledialog, ttk
from tkinterdnd2 import COPY, DND_FILES, REFUSE_DROP, TkinterDnD

import pypdfium2 as pdf
import win32print
import win32ui
from PIL import Image, ImageDraw, ImageTk, ImageWin
from reportlab.pdfgen.canvas import Canvas
from reportlab.lib.utils import ImageReader

from check import verify, cca_roots, cca_issuers
import updates
from appearance import SHADOW, TICK, TICK_GREEN, preview_bytes

NAVY = '#152b42'
TEAL = '#00756b'
PAPER = '#e3eaf0'


def render(doc, index, width, height, printing=False):
    page = doc[index]
    try:
        w, h = page.get_size()
        scale = min(width/w, height/h, 4200/max(w, h))
        bitmap = page.render(scale=scale, draw_annots=True,
                             optimize_mode='print' if printing else None)
        try:
            return bitmap.to_pil().convert('RGB')
        finally:
            bitmap.close()
    finally:
        page.close()


def marked_copy(doc):
    output = BytesIO()
    canvas = Canvas(output, pageCompression=1)
    canvas.setTitle('SealView - unsigned verification copy')
    for index in range(len(doc)):
        w, h = doc.get_page_size(index)
        image = render(doc, index, w*4, h*4)
        canvas.setPageSize((w, h))
        canvas.drawImage(ImageReader(image), 0, 0, w, h)
        canvas.showPage()
    canvas.save()
    return output.getvalue()


class DocInfo(ct.Structure):
    _fields_ = [('size', ct.c_int), ('name', ct.c_wchar_p), ('output', ct.c_wchar_p),
                ('datatype', ct.c_wchar_p), ('flags', ct.c_uint)]


def print_pages(doc, printer, pages, output=None):
    dc = win32ui.CreateDC()
    dc.CreatePrinterDC(printer)
    try:
        hdc = ct.c_void_p(dc.GetSafeHdc())
        info = DocInfo(ct.sizeof(DocInfo), 'SealView document', output)
        if ct.windll.gdi32.StartDocW(hdc, ct.byref(info)) <= 0:
            raise RuntimeError('Print job cancelled or unavailable.')
        try:
            width, height = dc.GetDeviceCaps(8), dc.GetDeviceCaps(10)
            for index in pages:
                image = render(doc, index, width, height, True)
                ratio = min(width/image.width, height/image.height)
                w, h = round(image.width*ratio), round(image.height*ratio)
                x, y = (width-w)//2, (height-h)//2
                dc.StartPage()
                ImageWin.Dib(image).draw(hdc.value, (x, y, x+w, y+h))
                dc.EndPage()
            dc.EndDoc()
        except Exception:
            dc.AbortDoc()
            raise
    finally:
        dc.DeleteDC()


def button(parent, text, action, color=NAVY):
    b = tk.Button(parent, text=text, command=action, bg=color, fg='white',
                  activebackground='#28617c', activeforeground='white',
                  relief='flat', cursor='hand2', padx=13, pady=6, bd=0)
    b.pack(side='left', padx=3, pady=10)
    return b


class Reader(TkinterDnD.Tk):
    def __init__(self):
        super().__init__()
        self.iconbitmap(str(Path(__file__).with_name('SealView.ico')))
        self.geometry('970x760')
        self.minsize(850, 500)
        self.option_add('*Font', '{Segoe UI} 10')
        self.doc = self.pending = None
        self.pool = ThreadPoolExecutor(max_workers=2)
        self.refreshing = False
        self.update_future = None
        self.online = tk.BooleanVar(value=updates.read('offline') != b'1')
        self.notified = ''
        top = tk.Frame(self, bg=NAVY, padx=16)
        top.pack(fill='x')
        tk.Label(top, text='SealView', font=('Segoe UI', 15, 'bold'),
                 fg='white', bg=NAVY).pack(side='left', padx=(0, 20))
        button(top, 'Open PDF', self.choose, TEAL)
        self.save_button = button(top, 'Save', self.save_copy, TEAL)
        self.save_button.config(disabledforeground='#cae6e4')
        self.controls = [button(top, '‹', lambda: self.turn(-1))]
        self.counter = tk.Label(top, text='– / –', width=11, bg=NAVY, fg='white')
        self.counter.pack(side='left')
        for label, action in [('›', lambda: self.turn(1)), ('−', lambda: self.zoom(.8)),
                              ('Fit', lambda: self.zoom(0)), ('+', lambda: self.zoom(1.25)),
                              ('Print', self.print_dialog), ('Close', self.clear)]:
            self.controls.append(button(top, label, action))
        icon = Image.new('RGBA', (200, 200))
        pen = ImageDraw.Draw(icon)
        points = [(2*x, 200-2*y) for x, y in TICK]
        pen.polygon([(x+2*SHADOW[0], y-2*SHADOW[1]) for x, y in points], fill='black')
        pen.polygon(points, fill=TICK_GREEN)
        pen.line(points + points[:1], fill='black', width=2)
        self.tick = ImageTk.PhotoImage(icon.resize((28, 28), Image.Resampling.LANCZOS))
        self.status = tk.Label(self, anchor='w', padx=12, pady=10, compound='left',
                               font=('Segoe UI', 11, 'bold'))
        self.status.pack(fill='x')
        footer = tk.Frame(self, bg='white', padx=14)
        footer.pack(side='bottom', fill='x')
        credit = tk.Label(footer, text='Created by IceJocker', cursor='hand2', fg=TEAL,
                          font=('Segoe UI', 10, 'bold'), bg='white', takefocus=True)
        credit.pack(side='right')
        for event in ('<Button-1>', '<Return>'):
            credit.bind(event, lambda _: webbrowser.open('https://github.com/IceJocker'))
        self.feed = tk.Button(footer, text='Updates', command=self.update_options,
                              fg=TEAL, bg='white', relief='flat', cursor='hand2', pady=7)
        self.feed.pack(side='left')
        self.canvas = c = tk.Canvas(self, bg=PAPER, highlightthickness=0)
        for orient, view in [('vertical', c.yview), ('horizontal', c.xview)]:
            bar = ttk.Scrollbar(self, orient=orient, command=view)
            bar.pack(side='right' if orient == 'vertical' else 'bottom',
                     fill='y' if orient == 'vertical' else 'x')
            c.configure(**{('y' if orient == 'vertical' else 'x')+'scrollcommand': bar.set})
        c.pack(fill='both', expand=True)
        c.bind('<Configure>', self.schedule)
        c.bind('<MouseWheel>', lambda e: c.yview_scroll(-int(e.delta/120), 'units'))
        self.bind('<Control-o>', lambda e: self.choose())
        self.bind('<Control-p>', lambda e: self.print_dialog())
        self.bind('<Control-s>', lambda e: self.save_copy())
        self.bind('<Left>', lambda e: self.turn(-1))
        self.bind('<Right>', lambda e: self.turn(1))
        self.drop_target_register(DND_FILES)
        self.dnd_bind('<<Drop>>', self.drop_pdf)
        self.clear()
        self.after(10,self.monitor)
        self.protocol('WM_DELETE_WINDOW',self.exit_app)

    def exit_app(self):
        self.pool.shutdown(wait=False,cancel_futures=True)
        self.destroy()

    def monitor(self):
        self.refresh()
        self.after(3600000,self.monitor)

    def update_options(self):
        d=tk.Toplevel(self, padx=18, pady=16)
        d.title('SealView '+updates.VERSION)
        d.transient(self)
        d.grab_set()
        tk.Label(d, text=updates.summary(cca_roots()),font=('Segoe UI',10,'bold')).pack(anchor='w')
        tk.Label(d,wraplength=440,justify='left',text=(
            'Daily checks for CCA India certificates, revocation lists and new releases on GitHub. '
            'For trusted signatures, SealView can request the issuer’s public revocation list. '
            'No PDF or password is uploaded. Reopen documents after updating.')).pack(pady=12)
        def toggle():
            updates.write('offline',b'0' if self.online.get() else b'1')
            self.refresh()
        tk.Checkbutton(d,text='Automatic updates and online revocation checks',
                       variable=self.online, command=toggle).pack(anchor='w')
        button(d,'Check now',lambda:(d.destroy(),self.refresh(True)),TEAL)
        button(d,'GitHub releases',lambda:webbrowser.open(updates.LATEST))
        button(d,'Close',d.destroy)

    def refresh(self,force=False):
        if self.refreshing:
            return
        roots=cca_roots()
        def finish(errors):
            self.refreshing=False
            tag=updates.release()
            note=('  ·  '+tag+' available') if tag else ('  ·  Refresh incomplete' if errors else '')
            self.feed.config(text='Updates  |  '+updates.summary(roots)+note)
            if tag and tag!=self.notified:
                self.notified=tag
                if messagebox.askyesno('SealView update',f'{tag} is available. Open the GitHub release page?'):
                    webbrowser.open(updates.LATEST)
            elif force:
                messagebox.showinfo('Updates',('Could not refresh: '+', '.join(errors)+'. Cached data retained.'
                    if errors else 'Checks complete. Reopen any signed PDF to use the refreshed data.'))
        if not force and not self.online.get():
            finish([])
            return
        self.refreshing=True
        self.feed.config(text='Checking for updates…')
        future=self.pool.submit(lambda:updates.refresh(roots,cca_issuers(roots),force))
        self.update_future=future
        def done():
            if not future.done():
                self.after(150,done)
                return
            finish(['update service'] if future.exception() else future.result())
        done()

    def drop_pdf(self, event):
        files = self.tk.splitlist(event.data)
        if len(files) != 1 or Path(files[0]).suffix.lower() != '.pdf':
            self.after_idle(lambda: messagebox.showinfo('SealView', 'Drop one PDF at a time.', parent=self))
            return REFUSE_DROP
        # Finish the Windows drag operation before showing a password dialog.
        self.after_idle(self.open_pdf, files[0])
        return COPY

    def clear(self):
        if self.doc is not None:
            self.doc.close()
        self.doc = self.photo = None
        self.index, self.factor = 0, 1
        self.title('SealView  •  PDF reader')
        self.save_button.config(state='disabled')
        self.source = None
        self.original = None
        self.can_save_marked = False
        self.counter.config(text='– / –')
        self.status.config(image='', text='Signature verification', bg='white', fg=NAVY)
        for b in self.controls:
            b.config(state='disabled')
        self.draw()

    def choose(self):
        path = filedialog.askopenfilename(filetypes=[('PDF documents', '*.pdf')])
        if path:
            self.open_pdf(path)

    def open_pdf(self, path):
        password = None
        try:
            data = Path(path).read_bytes()
            while True:
                try:
                    doc = pdf.PdfDocument(data, password=password)
                    break
                except pdf.PdfiumError as exc:
                    if exc.err_code != pdf.raw.FPDF_ERR_PASSWORD:
                        raise
                    password = simpledialog.askstring('Locked PDF',
                        'Enter PDF password:' if password is None else 'Incorrect password. Try again:',
                        show='•', parent=self)
                    if password is None:
                        return
            doc.init_forms()
            if not len(doc):
                raise ValueError()
        except Exception:
            messagebox.showerror('Open PDF', 'Unable to read this PDF.')
            return
        self.clear()
        self.doc = doc
        self.original = data
        self.source = Path(path).resolve()
        self.title(f'SealView  •  {self.source.name}')
        printable = bool(pdf.raw.FPDF_GetDocPermissions(doc) & 4)
        self.status.config(text='Checking signature and revocation information…')
        self.controls[-1].config(state='normal')
        self.turn(0)
        online=self.online.get()
        refresh=self.update_future if online and pdf.raw.FPDF_GetSignatureCount(doc)>0 else None
        def inspect():
            # Give an in-progress startup refresh time to install the new issuer.
            if refresh is not None:
                wait([refresh],timeout=8)
            return verify(data,password,online)
        future=self.pool.submit(inspect)
        def done():
            if self.doc is not doc:
                return
            if not future.done():
                self.after(80,done)
                return
            result=(False,'Verification unavailable','Could not complete this check.') if future.exception() else future.result()
            self.apply_result(doc,data,password,printable,result)
        done()

    def apply_result(self,doc,data,password,printable,result):
        ok, name, detail = result
        self.save_button.config(state='normal')
        if ok:
            try:
                preview = preview_bytes(data, password)
                if preview:
                    display = pdf.PdfDocument(preview, password=password)
                    display.init_forms()
                    doc.close()
                    self.doc = display
                    self.can_save_marked = printable
            except Exception:
                # Unsupported layouts must retain the original page and verification result.
                pass
        self.status.config(image=self.tick if ok else '', text=f'{name}    |    {detail}',
                           wraplength=self.winfo_width()-90,
                           bg='#d9f6eb' if ok else '#fff1d5', fg='#006244' if ok else '#834500')
        for b in self.controls:
            b.config(state='normal')
        if not printable:
            self.controls[-2].config(state='disabled')
        self.turn(0)

    def save_copy(self):
        if self.save_button['state'] != 'normal':
            return
        marked = False
        if self.can_save_marked:
            marked = messagebox.askyesnocancel('Save PDF',
                'Keep the green tick shown in the signature box?\n\n'
                'Yes: Save an unsigned copy without password protection.\n'
                'No: Save an exact copy with the original signature and protection.')
            if marked is None:
                return
        suffix = ' - SealView copy.pdf' if marked else ' - copy.pdf'
        path = filedialog.asksaveasfilename(title='Save PDF copy', defaultextension='.pdf',
            initialfile=self.source.stem+suffix, filetypes=[('PDF', '*.pdf')])
        if not path:
            return
        try:
            self.config(cursor='watch')
            self.update_idletasks()
            data = marked_copy(self.doc) if marked else self.original
            with open(path, 'xb') as out:
                out.write(data)
        except FileExistsError:
            messagebox.showerror('File already exists', 'Choose a new filename to preserve existing PDFs.')
        except Exception as exc:
            messagebox.showerror('Unable to save copy', str(exc))
        else:
            messagebox.showinfo('Copy saved', f'Saved to {path}')
        finally:
            self.config(cursor='')

    def turn(self, delta):
        if self.doc and 0 <= self.index + delta < len(self.doc):
            self.index += delta
            self.counter.config(text=f'{self.index+1} / {len(self.doc)}')
            self.draw()
            self.canvas.yview_moveto(0)

    def zoom(self, ratio):
        self.factor = max(.5, min(6, self.factor*ratio)) if ratio else 1
        self.draw()

    def schedule(self, event):
        if self.pending:
            self.after_cancel(self.pending)
        self.pending = self.after(100, self.draw)

    def draw(self):
        c = self.canvas
        c.delete('all')
        w, h = c.winfo_width(), c.winfo_height()
        c.config(scrollregion=(0, 0, w, h))
        if self.doc is None:
            c.create_text(w/2, h/2-34, text='Drop a PDF here or click Open PDF',
                          font=('Segoe UI', 20, 'bold'), fill=NAVY)
            c.create_text(w/2, h/2+10, text='Check signed PDFs from government departments, businesses and individuals.',
                          font=('Segoe UI', 12), fill='#486077')
            c.create_text(w/2, h/2+56, text='Ctrl + O   •   Files stay on this computer', fill=TEAL)
            return
        try:
            image = render(self.doc, self.index, max(1,w-36)*self.factor, max(1,h-36)*self.factor)
            self.photo = ImageTk.PhotoImage(image)
            w, h = max(w, image.width+36), max(h, image.height+36)
            c.config(scrollregion=(0, 0, w, h))
            c.create_image(w/2, h/2, image=self.photo)
        except Exception:
            c.create_text(w/2, h/2, text='Unable to display this page.')

    def print_dialog(self):
        if not self.doc or self.controls[-2]['state'] == 'disabled':
            return
        try:
            printers = [p[2] for p in win32print.EnumPrinters(6)]
            default = win32print.GetDefaultPrinter()
        except Exception:
            messagebox.showerror('Print', 'Check your Windows printer settings.')
            return
        dialog = tk.Toplevel(self, padx=22, pady=16)
        dialog.title('Print PDF')
        dialog.transient(self)
        dialog.grab_set()
        choice = ttk.Combobox(dialog, values=printers, state='readonly', width=44)
        choice.set(default)
        choice.pack(pady=8)
        scope = tk.StringVar(value='all')
        for value, label in [('all', 'All pages'), ('one', f'Current page ({self.index+1})')]:
            ttk.Radiobutton(dialog, text=label, value=value, variable=scope).pack(anchor='w')

        def send():
            printer = choice.get()
            output = None
            if printer == 'Microsoft Print to PDF':
                output = filedialog.asksaveasfilename(parent=dialog, defaultextension='.pdf',
                                                       filetypes=[('PDF', '*.pdf')])
                if not output:
                    return
            pages = range(len(self.doc)) if scope.get() == 'all' else [self.index]
            dialog.destroy()
            try:
                print_pages(self.doc, printer, pages, output)
            except Exception as exc:
                messagebox.showerror('Print failed', str(exc))

        button(dialog, 'Print', send, TEAL)
        button(dialog, 'Cancel', dialog.destroy)


if __name__ == '__main__':
    ct.windll.shell32.SetCurrentProcessExplicitAppUserModelID('SealView.Reader')
    ct.windll.user32.SetProcessDPIAware()
    app = Reader()
    if len(sys.argv) > 1 and sys.argv[1]:
        app.after(150, app.open_pdf, sys.argv[1])
    app.mainloop()
