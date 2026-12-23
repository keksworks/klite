package klite.jdbc

import klite.BusinessException

class AlreadyExistsException(cause: Throwable? = null): BusinessException(cause?.message?.let {
  val pos = it.indexOf("Detail: ")
  ifOrNull(pos >= 0) { it.substring(pos + 8).replace("Key \\((.*)\\)=\\((.*)\\) already exists.".toRegex(), "errors.alreadyExists: $1=$2") }
} ?: "errors.alreadyExists", cause)

class StaleEntityException: BusinessException("errors.staleEntity")
