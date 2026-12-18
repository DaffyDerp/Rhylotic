package com.daffyderp.rhylotic

import android.app.Application
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.data.DataContainerOwner

class RhyloticApplication : Application(), DataContainerOwner {
    override val data: DataContainer by lazy { DataContainer(this) }
}
