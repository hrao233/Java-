' This x64 custom action reads the official runtime's machine registration.
Dim shell, key, installed, version, readFailed, minimum, parts, i, actual, required
Session.Property("FmVcRuntimeValid") = "0"
Set shell = CreateObject("WScript.Shell")
key = "HKLM\SOFTWARE\Microsoft\VisualStudio\14.0\VC\Runtimes\x64\"
On Error Resume Next
installed = shell.RegRead(key & "Installed")
version = shell.RegRead(key & "Version")
readFailed = (Err.Number <> 0)
Err.Clear
On Error GoTo 0
If Not readFailed And installed = 1 Then
    If LCase(Left(version, 1)) = "v" Then version = Mid(version, 2)
    parts = Split(version, ".")
    minimum = Split("@FM_MIN_VC_RUNTIME@", ".")
    If UBound(parts) = UBound(minimum) Then
        Dim format
        Set format = New RegExp
        format.Pattern = "^[0-9]{1,5}(\.[0-9]{1,5}){3}$"
        If format.Test(version) Then
            For i = 0 To UBound(minimum)
                actual = CLng(parts(i))
                required = CLng(minimum(i))
                If actual <> required Then Exit For
            Next
            If actual >= required Then Session.Property("FmVcRuntimeValid") = "1"
        End If
    End If
End If
