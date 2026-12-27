// Command engine is a device check: it runs the rule engine and reports time and memory.
package main

import (
	"encoding/json"
	"fmt"
	"log/slog"
	"os"
	"runtime"
	"strings"
	"time"

	"lifeos.dev/go-engine/engine"
)

// evaluate reads {"rules":[...],"event":{...}} from stdin and prints the actions.
func evaluate() error {
	var in struct {
		Rules json.RawMessage `json:"rules"`
		Event json.RawMessage `json:"event"`
	}
	if err := json.NewDecoder(os.Stdin).Decode(&in); err != nil {
		return err
	}
	out, err := engine.Evaluate(string(in.Rules), string(in.Event))
	if err != nil {
		return err
	}
	fmt.Print(out)
	return nil
}

func main() {
	if len(os.Args) > 1 && os.Args[1] == "-eval" {
		if err := evaluate(); err != nil {
			slog.Error("evaluation failed", "error", err)
			os.Exit(1)
		}
		return
	}
	rule := `{"id":"r","trigger":"TASK_COMPLETED","containsText":"deploy","action":"NOTIFY","actionText":"Done","enabled":true}`
	rules := "[" + strings.TrimSuffix(strings.Repeat(rule+",", 50), ",") + "]"
	event := `{"type":"TASK_COMPLETED","subject":"Deploy app"}`

	const runs = 1000
	start := time.Now()
	for range runs {
		if _, err := engine.Evaluate(rules, event); err != nil {
			slog.Error("evaluation failed", "error", err)
			os.Exit(1)
		}
	}
	elapsed := time.Since(start)

	var mem runtime.MemStats
	runtime.ReadMemStats(&mem)
	fmt.Printf("platform: %s/%s\n", runtime.GOOS, runtime.GOARCH)
	fmt.Printf("average per event (50 rules): %s\n", elapsed/runs)
	fmt.Printf("memory obtained from OS: %.1f MB\n", float64(mem.Sys)/(1<<20))
}
