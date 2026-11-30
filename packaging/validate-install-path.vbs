' JDK 21's app-image launcher can fail when the install directory is outside
' the host Windows code page. Restrict the first release to printable ASCII.
Dim path, i, unit
path = Session.TargetPath("INSTALLDIR")
For i = 1 To Len(path)
    unit = AscW(Mid(path, i, 1))
    If unit < 32 Or unit > 126 Then
        Session.Property("FM_INVALID_INSTALL_PATH") = "1"
        Exit For
    End If
Next
