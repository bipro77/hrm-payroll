import { describe, expect, it } from "vitest";
import { buildTree, countPeople, initials, type OrgNode } from "./orgChart";

const person = (id: number, managerId: number | null, name = `Person ${id}`): OrgNode =>
  ({ id, name, designation: null, department: null, managerId });

describe("buildTree", () => {
  it("puts people under their manager", () => {
    const roots = buildTree([person(1, null), person(2, 1), person(3, 1), person(4, 2)]);

    expect(roots).toHaveLength(1);
    expect(roots[0].reports.map((r) => r.id)).toEqual([2, 3]);
    expect(roots[0].reports[0].reports.map((r) => r.id)).toEqual([4]);
  });

  it("shows several tops side by side", () => {
    expect(buildTree([person(1, null), person(2, null)]).map((r) => r.id)).toEqual([1, 2]);
  });

  it("treats someone whose manager is not in the list as a top", () => {
    expect(buildTree([person(5, 99)]).map((r) => r.id)).toEqual([5]);
  });

  it("returns nothing for an empty company", () => {
    expect(buildTree([])).toEqual([]);
  });

  it("still shows everyone if bad data holds a loop, and does not run forever", () => {
    const roots = buildTree([person(1, 2), person(2, 1), person(3, null)]);

    expect(countPeople(roots)).toBe(3);
  });

  it("does not change the list it was given", () => {
    const nodes = [person(1, null), person(2, 1)];
    buildTree(nodes);

    expect(nodes[0]).not.toHaveProperty("reports");
  });
});

describe("countPeople", () => {
  it("counts every level", () => {
    expect(countPeople(buildTree([person(1, null), person(2, 1), person(3, 2)]))).toBe(3);
  });
});

describe("initials", () => {
  it.each([
    ["Nadia Karim", "NK"],
    ["  arif   hossain  ", "AH"],
    ["Madonna", "M"],
    ["Jean Claude Van Damme", "JD"],
    ["", "?"],
  ])("%j gives %s", (name, expected) => {
    expect(initials(name)).toBe(expected);
  });
});
