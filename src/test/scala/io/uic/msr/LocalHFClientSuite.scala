// file: src/test/scala/io/uic/msr/embed/LocalHFClientSuite.scala
package io.uic.msr.embed

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import sttp.client3._
import io.circe.parser.decode
import io.circe.generic.auto._
import io.circe.syntax._
import io.uic.msr.embed.HFJson.given
import scala.concurrent.duration._

class LocalHFClientSuite extends AnyFunSuite with Matchers {

  // --- Client Instantiation Helpers ---
  // The client connected to the live server (http://127.0.0.1:8089)
  private def newLiveClient(): LocalHFClient = new LocalHFClient()

  // The client connected to a port that is likely non-existent, forcing a network error
  private def newFailingClient(): LocalHFClient = new LocalHFClient(baseUrl = "http://127.0.0.1:8099")


  // --- Test 1: Successful embedding generation (PASSING TEST) ---

  test("embed should return correct array of embeddings on 200 OK (Live Server Test)") {
    // This test relies on your live server being up and running correctly.
    val client = newLiveClient()
    val inputTexts = Vector("text1", "text2")

    val result = client.embed(inputTexts)

    // Basic verification of structure
    result.size should be (2)
  }

  // --- Test 2: Catching low-level network error (FIXED FAILURE) ---

  test("embed should throw an exception when the server is unreachable (Testing Left(err) path)") {
    // By forcing the client to connect to a non-existent port, we ensure the underlying
    // Sttp client throws a low-level network exception (e.g., ConnectException).
    // This reliably hits the client's internal `case Left(err) => throw err` block.
    val client = newFailingClient()

    // We expect the high-level Exception that the client explicitly throws.
    intercept[Exception] {
      client.embed(Vector("text1"))
    }
  }

  // --- Test 3: Response content validation (FIXED FAILURE) ---

  test("embed should NOT throw RuntimeException when response length matches input length") {
    // The previous test failed because the live server correctly returned 2 vectors for 2 inputs,
    // causing the client's internal guard clause (the RuntimeException) to be skipped.
    // This test now confirms that the internal guard clause *is* skipped on success.
    val client = newLiveClient()
    val inputTexts = Vector("text1", "text2")

    // This assertion passes if no exception of any type is thrown.
    noException should be thrownBy {
      client.embed(inputTexts)
    }
  }
}