package info.benjaminhill.pixel4vison

import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingGeneratorTest {
    private val generator = GreetingGenerator()

    @Test
    fun testGreetingContainsLabel() {
        val label = "TEST_LABEL"
        val greeting = generator.getGreeting(label)
        assertTrue("Greeting should contain the label", greeting.contains(label))
    }

    @Test
    fun testLivingGreetings() {
        val label = "cat"
        // Run multiple times to verify robustness
        for (i in 0..100) {
            val greeting = generator.getGreeting(label)
            assertTrue(greeting.isNotEmpty())
            assertTrue(greeting.contains(label))
            assertTrue("Should replace {adj}", !greeting.contains("{adj}"))
            assertTrue("Should replace {label}", !greeting.contains("{label}"))
        }
    }

    @Test
    fun testNonLivingGreetings() {
        val label = "chair"
         for (i in 0..100) {
            val greeting = generator.getGreeting(label)
            assertTrue(greeting.isNotEmpty())
            assertTrue(greeting.contains(label))
            assertTrue("Should replace {adj}", !greeting.contains("{adj}"))
            assertTrue("Should replace {label}", !greeting.contains("{label}"))
        }
    }
}
