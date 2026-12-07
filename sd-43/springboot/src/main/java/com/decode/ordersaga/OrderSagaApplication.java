/*
 * Video 43: Saga Pattern (Decode System Design)
 * PROBLEM:  stock reserved, Rahul charged 20,000, courier booking fails: no phone, no refund.
 * SOLUTION: Temporal saga: every step has an undo (compensation); a failure runs the undos in reverse.
 *           The saga state lives in the Temporal server, so the order goes on even if the app that started it crashes.
 * Run: mvn spring-boot:run   (starts an in-memory Temporal server for the demo)
 */
package com.decode.ordersaga;

import com.decode.ordersaga.problem.NoCompensation;
import io.temporal.api.enums.v1.EventType;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OrderSagaApplication implements CommandLineRunner {

    @Value("${temporal.task-queue}") String taskQueue;
    @Value("${saga.step-timeout-seconds}") int stepTimeout;
    @Value("${saga.max-attempts}") int maxAttempts;
    @Value("${saga.initial-backoff-seconds}") int backoff;

    public static void main(String[] args) { System.exit(SpringApplication.exit(SpringApplication.run(OrderSagaApplication.class, args))); }

    @Override
    public void run(String... args) throws Exception {
        OrderWorkflowImpl.stepTimeoutSeconds = stepTimeout;
        OrderWorkflowImpl.maxAttempts = maxAttempts;
        OrderWorkflowImpl.initialBackoffSeconds = backoff;

        // ---- PROBLEM ----
        ShopKartServices plain = new ShopKartServices("no saga");
        plain.courierDown = true;
        System.out.println("PROBLEM  order-1001, courier service down:");
        String r = NoCompensation.placeOrder(plain, "order-1001", 20000);
        System.out.println("PROBLEM  result: " + r + " -> Rahul charged " + plain.charged.get("order-1001")
                + ", phone " + plain.stock.get("order-1001") + ", no delivery, no refund");

        // ---- SOLUTION (demo: in-memory Temporal server; production: WorkflowServiceStubs to temporal.target) ----
        TestWorkflowEnvironment env = TestWorkflowEnvironment.newInstance(
                TestEnvironmentOptions.newBuilder().setUseTimeskipping(false).build());
        WorkflowClient client = env.getWorkflowClient();

        ShopKartServices services = new ShopKartServices("worker");
        WorkerFactory factory1 = WorkerFactory.newInstance(client);
        Worker w1 = factory1.newWorker(taskQueue);
        w1.registerWorkflowImplementationTypes(OrderWorkflowImpl.class);
        w1.registerActivitiesImplementations(services);
        factory1.start();

        System.out.println("SOLUTION order-1002, same failure, Temporal saga:");
        services.courierDown = true;
        String r2 = start(client, "order-1002").getResult(String.class);
        System.out.println("SOLUTION result: " + r2 + " -> Rahul charged " + services.charged.get("order-1002")
                + " (net), phone " + services.stock.get("order-1002"));

        System.out.println("SOLUTION order-1003, courier glitch (fails twice, then works):");
        services.courierDown = false; services.courierFailuresLeft = 2;
        System.out.println("SOLUTION result: " + start(client, "order-1003").getResult(String.class) + " (retry policy, no undo needed)");

        // ---- saga state: the checkout app crashes right after starting the order ----
        System.out.println("SOLUTION order-1004, checkout app crashes after the payment step:");
        services.courierFailuresLeft = 1;
        start(client, "order-1004");
        while (services.chargeCalls.get() < 3) Thread.sleep(20);     // payment for order-1004 done
        System.out.println("   [checkout-app] *** CRASH: the app that started order-1004 is gone ***");

        WorkflowClient restartedApp = env.getWorkflowClient();          // the app comes back
        WorkflowStub byOrderId = restartedApp.newUntypedWorkflowStub("order-1004");   // look it up by order id
        System.out.println("SOLUTION restarted app asks Temporal for order-1004: " + byOrderId.getResult(String.class)
                + " (the saga went on without the app)");
        try {
            start(restartedApp, "order-1004");                       // the restarted app tries to place it again
        } catch (WorkflowExecutionAlreadyStarted e) {
            System.out.println("SOLUTION starting order-1004 again: refused, workflow id = order id (no second charge)");
        }
        long done = restartedApp.fetchHistory("order-1004").getEvents().stream()
                .filter(e -> e.getEventType() == EventType.EVENT_TYPE_ACTIVITY_TASK_COMPLETED).count();
        System.out.println("SOLUTION saga state of order-1004 in Temporal: " + done + " steps completed, payment charged "
                + services.charged.get("order-1004") + " once");

        factory1.shutdownNow();
        env.close();
    }

    private WorkflowStub start(WorkflowClient client, String orderId) {
        OrderWorkflow wf = client.newWorkflowStub(OrderWorkflow.class,
                WorkflowOptions.newBuilder().setTaskQueue(taskQueue)
                        .setWorkflowId(orderId)                                   // workflow id = order id: one saga per order
                        .setWorkflowIdReusePolicy(WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
                        .build());
        WorkflowClient.start(wf::placeOrder, orderId, 20000);
        return WorkflowStub.fromTyped(wf);
    }
}
