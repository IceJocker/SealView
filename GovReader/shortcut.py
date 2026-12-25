from pathlib import Path
import ctypes
import os
import subprocess
import winreg

from PIL import Image, ImageDraw
from win32com.client import Dispatch

folder = Path(__file__).resolve().parent
icon = folder / 'SealView.ico'
art = Image.new('RGBA', (512, 512))
pen = ImageDraw.Draw(art)
pen.rounded_rectangle((20, 20, 492, 492), 115, '#122e4b')
pen.rounded_rectangle((112, 78, 376, 427), 32, '#f7fcff')
for y, end in [(145, 325), (199, 291), (253, 230)]:
    pen.rounded_rectangle((158, y, end, y+20), 10, '#427498')
pen.ellipse((213, 213, 467, 467), '#00a780', '#122e4b', 17)
pen.line([(280, 343), (324, 386), (405, 294)], 'white', 27, joint='curve')
art.save(icon, sizes=[(n, n) for n in (16, 24, 32, 48, 64, 128, 256)])

exe = folder / 'SealView.exe'
compiler = Path(os.environ['WINDIR']) / 'Microsoft.NET/Framework/v4.0.30319/csc.exe'
subprocess.run([compiler, '/nologo', '/target:winexe', '/win32icon:SealView.ico',
                '/out:SealView.exe', 'SealView.cs'], cwd=folder, check=True)

shell = Dispatch('WScript.Shell')
desktop = Path(shell.SpecialFolders('Desktop'))
link = shell.CreateShortcut(str(desktop / 'SealView.lnk'))
link.TargetPath = str(exe)
link.Arguments = ''
link.WorkingDirectory = str(folder)
link.IconLocation = f'{icon},0'
link.Description = 'SealView | Read PDFs and check digital signatures offline'
link.Save()


def register(path, name, value):
    with winreg.CreateKey(winreg.HKEY_CURRENT_USER, path) as key:
        winreg.SetValueEx(key, name, 0, winreg.REG_SZ, value)


# Advertise the handler without changing the user's default application.
classes = 'Software\\Classes\\'
app = classes + r'Applications\SealView.exe'
prog = classes + 'SealView.PDF'
register(app, 'FriendlyAppName', 'SealView')
register(app + r'\SupportedTypes', '.pdf', '')
register(prog, '', 'SealView PDF Document')
register(prog + r'\Application', 'ApplicationName', 'SealView')
register(prog + r'\Application', 'ApplicationIcon', f'"{exe}",0')
for base in (app, prog):
    register(base + r'\DefaultIcon', '', f'"{exe}",0')
    register(base + r'\shell\open\command', '', f'"{exe}" "%1"')
register(classes + r'.pdf\OpenWithProgids', 'SealView.PDF', '')
register(r'Software\Microsoft\Windows\CurrentVersion\App Paths\SealView.exe', '', str(exe))
ctypes.windll.shell32.SHChangeNotify(0x08000000, 0, None, None)
