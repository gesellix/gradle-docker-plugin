package de.gesellix.gradle.docker.tasks

import org.gradle.api.GradleException
import de.gesellix.docker.remote.api.ErrorDetail
import de.gesellix.docker.remote.api.CreateImageInfo
import de.gesellix.docker.authentication.AuthConfig
import de.gesellix.docker.client.DockerClient
import org.gradle.testfixtures.ProjectBuilder
import spock.lang.Specification

import java.time.Duration
import java.time.temporal.ChronoUnit

class DockerPullTaskSpec extends Specification {

  def project
  def task
  def dockerClient = Mock(DockerClient)

  def setup() {
    project = ProjectBuilder.builder().build()
    task = project.tasks.register('dockerPull', DockerPullTask).get()
    task.dockerClient = dockerClient
    task.pullTimeout = Duration.of(1, ChronoUnit.SECONDS)
  }

  def "delegates to dockerClient"() {
    given:
    task.authConfig = new AuthConfig(username: "user", password: "pass")
    task.imageName = "imageName"
    task.imageTag = "latest"
    task.registry = "registry.example.com:4711"

    when:
    task.pull()

    then:
    1 * dockerClient.encodeAuthConfig(new AuthConfig(username: "user", password: "pass")) >> "-foo-"
    then:
    1 * dockerClient.pull(_, _, "registry.example.com:4711/imageName", "latest", "-foo-") >> { args -> finishStream(args) }
  }
  def "fails with the message of the first error"() {
    given:
    task.imageName = "imageName"

    when:
    task.pull()

    then:
    1 * dockerClient.pull(*_) >> { args ->
      args[0].onNext(new CreateImageInfo(null, new ErrorDetail(null, "pull access denied for imageName, repository does not exist"), null, null))
      args[0].onFinished()
    }

    and:
    def e = thrown(GradleException)
    e.message == "Pull failed: pull access denied for imageName, repository does not exist"
  }

  def "fails when the pull doesn't finish before the timeout"() {
    given:
    task.imageName = "imageName"

    when:
    task.pull()

    then:
    1 * dockerClient.pull(*_)

    and:
    def e = thrown(GradleException)
    e.message == "Pull didn't finish before the timeout of PT1S"
  }

  def "fails when the pull stream fails"() {
    given:
    task.imageName = "imageName"

    when:
    task.pull()

    then:
    1 * dockerClient.pull(*_) >> { args -> args[0].onFailed(new IOException("connection reset")) }

    and:
    def e = thrown(GradleException)
    e.message == "Pull failed: connection reset"
    e.cause.message == "connection reset"
  }

  // like the engine, close the stream, so that the task doesn't wait for its timeout
  static void finishStream(List args) {
    args[0].onFinished()
  }
}
