@RestController
@RequestMapping("/api")
public class TestController {

    @GetMapping("/hello")
    public String hello() {
        return "Hey";
    }

    @GetMapping("/greeting")
    public String greeting(@RequestParam(defaultValue = "User") String name) {
        return String.format("Hey %s", name);
    }

    @GetMapping("/sum")
    public ResponseEntity<SumResponse> sum(@RequestParam int a, @RequestParam int b) {
        int result = a + b;
        SumResponse response = new SumResponse(result);
        return ResponseEntity.ok(response);
    }

    private static class SumResponse {
        private final int result;

        public SumResponse(int result) {
            this.result = result;
        }

        public int getResult() {
            return result;
        }
    }
}
