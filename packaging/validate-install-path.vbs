' Check the resolved directory before the MSI can remove a previous version.
Dim path, i, unit, valid
Session.Property("FmInstallPathValid") = "0"
path = Session.TargetPath("INSTALLDIR")
' MSI returns a trailing separator. Do not count it unless this is a drive root.
If Len(path) > 3 And Right(path, 1) = "\" Then path = Left(path, Len(path) - 1)
valid = Len(path) > 0 And Len(path) <= @FM_MAX_INSTALL_DIR@
If valid Then
    For i = 1 To Len(path)
        unit = AscW(Mid(path, i, 1))
        If unit < 32 Or unit > 126 Then
            valid = False
            Exit For
        End If
    Next
End If
If valid Then Session.Property("FmInstallPathValid") = "1"
