package de.gesellix.gradle.docker.tasks

import de.gesellix.docker.authentication.AuthConfig
import de.gesellix.docker.client.DockerClient
import de.gesellix.docker.remote.api.ErrorDetail
import de.gesellix.docker.remote.api.PushImageInfo
import de.gesellix.docker.remote.api.core.StreamCallback
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Duration
import java.time.temporal.ChronoUnit

class DockerPushTaskSpec extends Specification {

  def project
  def task
  def dockerClient = Mock(DockerClient)

  def setup() {
    project = ProjectBuilder.builder().build()
    task = project.tasks.register('dockerPush', DockerPushTask).get()
    task.dockerClient = dockerClient
    task.pushTimeout = Duration.of(1, ChronoUnit.SECONDS)
  }

  @Unroll
  def "delegates to dockerClient with registry=#registry"() {
    given:
    def authDetails = new AuthConfig("username": "gesellix",
                                     "password": "-yet-another-password-",
                                     "email": "tobias@gesellix.de",
                                     "serveraddress": "https://index.docker.io/v1/")
    task.repositoryName = "repositoryName"
    task.registry = registry
    task.authConfig = authDetails
//    task.authConfigEncoded = "--auth.base64--"

    when:
    task.push()

    then:
    1 * dockerClient.encodeAuthConfig(authDetails) >> "--auth.base64--"

    then:
    1 * dockerClient.push(_, _, "repositoryName", "--auth.base64--", registry) >> { args -> finishStream(args) }

    where:
    registry << [null, "registry.docker.io"]
  }

  def "fails with the message of the first error"() {
    given:
    task.repositoryName = "repositoryName"

    when:
    task.push()

    then:
    1 * dockerClient.push(_, _, "repositoryName", "", null) >> { StreamCallback<PushImageInfo> callback, Duration timeout, String image, String auth, String registry ->
      callback.onNext(new PushImageInfo(null, "Preparing", null))
      callback.onNext(null)
      callback.onNext(new PushImageInfo(new ErrorDetail(500, "failed to do request: Head https://example.com:5000/v2/"), null, null))
      callback.onFinished()
    }

    and:
    def e = thrown(GradleException)
    e.message == "Push failed: failed to do request: Head https://example.com:5000/v2/"
  }

  def "succeeds without errors"() {
    given:
    task.repositoryName = "repositoryName"

    when:
    task.push()

    then:
    1 * dockerClient.push(_, _, "repositoryName", "", null) >> { StreamCallback<PushImageInfo> callback, Duration timeout, String image, String auth, String registry ->
      callback.onNext(new PushImageInfo(null, "Pushed", null))
      callback.onFinished()
    }

    and:
    noExceptionThrown()
  }

  def "fails when the push doesn't finish before the timeout"() {
    given:
    task.repositoryName = "repositoryName"

    when:
    task.push()

    then:
    1 * dockerClient.push(*_)

    and:
    def e = thrown(GradleException)
    e.message == "Push didn't finish before the timeout of PT1S"
  }

  def "fails when the push stream fails"() {
    given:
    task.repositoryName = "repositoryName"

    when:
    task.push()

    then:
    1 * dockerClient.push(*_) >> { args -> args[0].onFailed(new IOException("connection reset")) }

    and:
    def e = thrown(GradleException)
    e.message == "Push failed: connection reset"
    e.cause.message == "connection reset"
  }

  // like the engine, close the stream, so that the task doesn't wait for its timeout
  static void finishStream(List args) {
    args[0].onFinished()
  }
}
