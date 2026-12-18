package com.daffyderp.rhylotic.core.data

import java.util.UUID

internal fun newId(): String = UUID.randomUUID().toString()
