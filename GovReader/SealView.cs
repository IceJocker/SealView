using System;
using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Windows.Forms;

[assembly: AssemblyTitle("SealView")]
[assembly: AssemblyProduct("SealView")]
[assembly: AssemblyVersion("1.0.0.0")]

class SealView
{
    [STAThread]
    static void Main(string[] args)
    {
        string folder = AppDomain.CurrentDomain.BaseDirectory;
        try
        {
            string arguments = "\""+Path.Combine(folder, "reader.py")+"\"";
            if (args.Length > 0)
            {
                string path = Path.GetFullPath(args[0]);
                if (!String.Equals(Path.GetExtension(path), ".pdf", StringComparison.OrdinalIgnoreCase))
                    throw new ArgumentException("Choose a PDF file to open with SealView.");
                arguments += " \"" + path + "\"";
            }
            Process.Start(new ProcessStartInfo {
                FileName = Path.Combine(folder, @".venv\Scripts\pythonw.exe"),
                Arguments = arguments,
                WorkingDirectory = folder,
                UseShellExecute = false
            });
        }
        catch (Exception e)
        {
            MessageBox.Show(e.Message, "SealView", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}
