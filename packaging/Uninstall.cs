using System;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Windows.Forms;
using Microsoft.Win32;

internal static class Uninstall
{
    // Match the installed product at this executable's location, not a fixed product code:
    // Windows Installer assigns a new product code during a major upgrade.
    private const string UpgradeCode = "{EA08D918-B57F-4DA2-8704-33EF88E9B709}";
    [DllImport("msi.dll", CharSet = CharSet.Unicode)]
    private static extern uint MsiEnumRelatedProducts(string upgradeCode, uint reserved, uint index, StringBuilder productCode);

    [STAThread]
    private static void Main()
    {
        try
        {
            string directory = Path.GetFullPath(AppDomain.CurrentDomain.BaseDirectory).TrimEnd('\\');
            string match = null;
            for (uint index = 0; ; index++)
            {
                var code = new StringBuilder(39);
                uint result = MsiEnumRelatedProducts(UpgradeCode, 0, index, code);
                if (result == 259) break;
                if (result != 0) throw new InvalidOperationException("无法查询 Windows Installer 产品：" + result);
                foreach (RegistryKey root in new[] { Registry.CurrentUser, Registry.LocalMachine })
                using (RegistryKey key = root.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Uninstall\" + code))
                {
                    if (key == null || Convert.ToInt32(key.GetValue("WindowsInstaller", 0)) != 1) continue;
                    string location = key.GetValue("InstallLocation") as string;
                    if (String.IsNullOrWhiteSpace(location) || !String.Equals(Path.GetFullPath(location).TrimEnd('\\'), directory, StringComparison.OrdinalIgnoreCase)) continue;
                    if (match != null) throw new InvalidOperationException("发现多个匹配的安装记录，请使用 Windows 设置中的卸载入口。");
                    match = code.ToString();
                }
            }
            if (match == null) throw new InvalidOperationException("未找到此目录对应的安装记录，请使用 Windows 设置中的卸载入口。");
            if (MessageBox.Show("确定卸载本地文件管理器吗？用户设置和个人文件会保留。", "卸载本地文件管理器", MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return;
            Process.Start(new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "msiexec.exe"), "/x " + match) { UseShellExecute = true });
        }
        catch (Exception error)
        {
            MessageBox.Show(error.Message, "无法启动卸载", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}
