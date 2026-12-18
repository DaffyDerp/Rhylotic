package com.daffyderp.rhylotic.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.data.DataContainerOwner

@Composable
internal fun dataContainer(): DataContainer =
    (LocalContext.current.applicationContext as DataContainerOwner).data
