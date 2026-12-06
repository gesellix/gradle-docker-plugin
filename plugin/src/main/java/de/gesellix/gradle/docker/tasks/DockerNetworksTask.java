package de.gesellix.gradle.docker.tasks;

import de.gesellix.docker.client.EngineResponseContent;
import de.gesellix.docker.remote.api.NetworkSummary;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import javax.inject.Inject;
import java.util.List;

@DisableCachingByDefault(because = "Delegate caching to Docker")
public class DockerNetworksTask extends GenericDockerTask {

  private EngineResponseContent<List<NetworkSummary>> networks;

  @Internal
  public EngineResponseContent<List<NetworkSummary>> getNetworks() {
    return networks;
  }

  @Inject
  public DockerNetworksTask(ObjectFactory objectFactory) {
    super(objectFactory);
    setDescription("Lists all networks");
  }

  @TaskAction
  public void networks() {
    getLogger().info("docker network ls");
    networks = getDockerClient().networks();
  }
}
