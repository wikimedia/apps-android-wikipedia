package org.wikipedia.search.interleave

/**
 * Thrown when both searches fail. It carries the empty list, so the list is still logged,
 * while the reader sees the error of the lexical search as its [cause].
 */
class InterleaveSearchFailedException(
    val listInfo: InterleaveListInfo,
    override val cause: Throwable
) : Exception(cause.message, cause)
