import API from "../../api/axios";

/** One person as the server describes them: names and titles only, never anything private. */
export interface OrgNode {
  id: number;
  name: string;
  designation: string | null;
  department: string | null;
  managerId: number | null;
}

export interface OrgTreeNode extends OrgNode {
  reports: OrgTreeNode[];
}

export const fetchOrgChart = async () => (await API.get<OrgNode[]>("/org-chart")).data;

/**
 * Turns the flat list into trees. A person is a top of the chart when they have no manager, or
 * their manager is not in the list. The server refuses loops, but if bad data ever holds one,
 * its members are still shown (the first of them as a top) rather than silently dropped.
 */
export function buildTree(nodes: OrgNode[]): OrgTreeNode[] {
  const byId = new Map<number, OrgTreeNode>(nodes.map((n) => [n.id, { ...n, reports: [] }]));
  const roots: OrgTreeNode[] = [];

  for (const node of byId.values()) {
    const manager = node.managerId === null ? undefined : byId.get(node.managerId);
    if (manager && manager !== node) manager.reports.push(node);
    else roots.push(node);
  }

  // Anyone not reachable from a top is part of a loop.
  const reached = new Set<number>();
  const visit = (node: OrgTreeNode) => {
    if (reached.has(node.id)) return;
    reached.add(node.id);
    node.reports.forEach(visit);
  };
  roots.forEach(visit);
  for (const node of byId.values()) {
    if (!reached.has(node.id)) {
      // Cut the loop here so rendering ends.
      const parent = node.managerId === null ? undefined : byId.get(node.managerId);
      if (parent) parent.reports = parent.reports.filter((r) => r !== node);
      roots.push(node);
      visit(node);
    }
  }
  return roots;
}

export function countPeople(roots: OrgTreeNode[]): number {
  return roots.reduce((sum, node) => sum + 1 + countPeople(node.reports), 0);
}

export function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  const first = parts[0][0];
  const last = parts.length > 1 ? parts[parts.length - 1][0] : "";
  return (first + last).toUpperCase();
}
