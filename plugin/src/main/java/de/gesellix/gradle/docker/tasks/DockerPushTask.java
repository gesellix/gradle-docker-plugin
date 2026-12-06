package de.gesellix.gradle.docker.tasks;

import de.gesellix.docker.remote.api.ErrorDetail;
import de.gesellix.docker.remote.api.PushImageInfo;
import de.gesellix.docker.remote.api.core.Cancellable;
import de.gesellix.docker.remote.api.core.StreamCallback;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import javax.inject.Inject;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

@DisableCachingByDefault(because = "Delegate caching to Docker")
public class DockerPushTask extends GenericDockerTask {

  private final Property<String> repositoryName;

  @Input
  public Property<String> getRepositoryName() {
    return repositoryName;
  }

  private final Property<String> registry;

  @Input
  @Optional
  public Property<String> getRegistry() {
    return registry;
  }

  public Duration pushTimeout = Duration.of(10, ChronoUnit.MINUTES);

  @Internal
  public Duration getPushTimeout() {
    return pushTimeout;
  }

  @Inject
  public DockerPushTask(ObjectFactory objectFactory) {
    super(objectFactory);
    setDescription("Push an image or a repository to a Docker registry server");

    repositoryName = objectFactory.property(String.class);
    registry = objectFactory.property(String.class);
  }

  @TaskAction
  public void push() {
    getLogger().info("docker push");
    List<PushImageInfo> infos = new ArrayList<>();
    CountDownLatch pushFinished = new CountDownLatch(1);
    AtomicReference<Exception> failure = new AtomicReference<>();
    StreamCallback<PushImageInfo> callback = new StreamCallback<>() {

      private Cancellable cancellable;

      @Override
      public void onStarting(Cancellable cancellable) {
        this.cancellable = cancellable;
      }

      @Override
      public void onNext(PushImageInfo element) {
        getLogger().info(element != null ? element.toString() : null);
        infos.add(element);
      }

      @Override
      public void onFailed(Exception e) {
        failure.set(e);
        pushFinished.countDown();
        if (cancellable != null) {
          cancellable.cancel();
        }
      }

      @Override
      public void onFinished() {
        getLogger().info("Push finished");
        pushFinished.countDown();
      }
    };
    getDockerClient().push(callback, pushTimeout, getRepositoryName().get(), getEncodedAuthConfig(), getRegistry().getOrNull());
    getLogger().debug("Waiting " + pushTimeout + " for the push to finish...");
    StreamFailures.await("Push", pushFinished, pushTimeout, failure);
    StreamFailures.failOnErrors("Push", infos, PushImageInfo::getErrorDetail, getLogger());
  }
}
