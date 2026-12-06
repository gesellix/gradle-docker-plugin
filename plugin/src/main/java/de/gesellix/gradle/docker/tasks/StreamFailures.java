package de.gesellix.gradle.docker.tasks;

import de.gesellix.docker.remote.api.ErrorDetail;
import org.gradle.api.GradleException;
import org.gradle.api.logging.Logger;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lets a task fail when a streaming operation (build, pull, push) didn't succeed.
 * <p>
 * The Docker engine answers such requests with status 200 and reports errors in the stream,
 * so the stream's content has to be checked as well.
 */
final class StreamFailures {

  private StreamFailures() {
  }

  /**
   * Waits for the stream to finish and fails when it didn't finish in time or failed technically.
   *
   * @param operation e.g. "Build", used in the error messages
   * @param failure   the exception passed to {@code StreamCallback#onFailed}, if any
   */
  static void await(String operation, CountDownLatch finished, Duration timeout, AtomicReference<Exception> failure) {
    boolean done;
    try {
      done = finished.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new GradleException(operation + " was interrupted", e);
    }
    if (!done) {
      throw new GradleException(operation + " didn't finish before the timeout of " + timeout);
    }
    Exception e = failure.get();
    if (e != null) {
      throw new GradleException(operation + " failed: " + e.getMessage(), e);
    }
  }

  /**
   * Logs every error the engine reported in the stream and fails with the message of the first one.
   *
   * @param operation e.g. "Build", used in the log and in the error message
   */
  static <T> void failOnErrors(String operation, List<T> infos, Function<T, ErrorDetail> errorDetail, Logger logger) {
    List<ErrorDetail> errors = infos.stream()
        .filter(Objects::nonNull)
        .map(errorDetail)
        .filter(Objects::nonNull)
        .collect(Collectors.toList());
    if (!errors.isEmpty()) {
      errors.forEach(e -> logger.error("{} error: code={}, message={}", operation, e.getCode(), e.getMessage()));
      ErrorDetail first = errors.get(0);
      throw new GradleException(operation + " failed: " + (first.getMessage() != null ? first.getMessage() : first));
    }
  }
}
