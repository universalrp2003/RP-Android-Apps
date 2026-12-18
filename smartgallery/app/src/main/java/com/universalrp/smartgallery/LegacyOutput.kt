package com.universalrp.smartgallery

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*

// Android 8–9: grant only the chosen destination, never request broad storage writes.
@Composable internal fun outputFolder():()->Uri? {
    var folder by remember { mutableStateOf<Uri?>(null) }
    val context=androidx.compose.ui.platform.LocalContext.current
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){folder=it;if(it!=null)android.widget.Toast.makeText(context,"Folder selected • Tap Save again to export",android.widget.Toast.LENGTH_LONG).show()}
    return {
        if(folder==null) pick.launch(null)
        folder
    }
}
internal fun ContentResolver.newCopy(tree:Uri,mime:String,ext:String,write:(Uri)->Unit):Uri {
    val parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
    val uri=checkNotNull(DocumentsContract.createDocument(this,parent,mime,"SmartGallery_${System.nanoTime()}.$ext"))
    try { write(uri);return uri } catch(t:Throwable){runCatching{DocumentsContract.deleteDocument(this,uri)};throw t}
}
