package engine

import (
	"errors"
	"testing"
)

func TestEvaluate(t *testing.T) {
	const rule = `[{"id":"1","trigger":"TASK_COMPLETED","containsText":" deploy ","action":"NOTIFY","actionText":"Done","enabled":true}]`
	const hit = `[{"ruleId":"1","kind":"NOTIFY","text":"Done"}]`
	cases := []struct {
		name, rules, event, want string
		invalid                  bool
	}{
		{"match ignores case", rule, `{"type":"TASK_COMPLETED","subject":"Deploy app"}`, hit, false},
		{"other trigger", rule, `{"type":"TASK_CREATED","subject":"Deploy app"}`, `[]`, false},
		{"other text", rule, `{"type":"TASK_COMPLETED","subject":"Backup"}`, `[]`, false},
		{"disabled", `[{"trigger":"A","action":"NOTIFY"}]`, `{"type":"A"}`, `[]`, false},
		{"forbidden action", `[{"trigger":"A","action":"SHELL","enabled":true}]`, `{"type":"A"}`, "", true},
		{"bad rules", `{`, `{"type":"A"}`, "", true},
		{"no type", `[]`, `{}`, "", true},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			got, err := Evaluate(c.rules, c.event)
			if errors.Is(err, ErrInvalidInput) != c.invalid || got != c.want {
				t.Fatalf("got %q, %v; want %q, invalid=%v", got, err, c.want, c.invalid)
			}
		})
	}
}
