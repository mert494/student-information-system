package com.example.sis.operator;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class OperatorCliTest {
    @Test void bootstrapCannotFallBackToEchoedPipedInput() {assertEquals(2,OperatorCli.run("bootstrap",null));}
    @Test void unknownOperatorCommandIsRejectedWithoutStartingApplication() {assertEquals(2,OperatorCli.run("arbitrary-role",null));}
}
