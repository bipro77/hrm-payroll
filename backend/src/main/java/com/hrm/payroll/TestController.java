package com.hrm.payroll;

@RestController
@RequestMapping("/api")
public class TestController {

    @GetMapping("/hello")
    public String hello() {
        return "Hello, World!";
    }

    @GetMapping("/greeting")
    public String greeting(@RequestParam(defaultValue = "User") String name) {
        return String.format("Hello, %s!", name);
    }

    @GetMapping("/sum")
    public ResponseEntity<SumResponse> sum(@RequestParam int a, @RequestParam int b) {
        int result = a + b;
        return ResponseEntity.ok(new SumResponse(result));
    }

    // DTO for sum response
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
