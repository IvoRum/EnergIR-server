package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateGroupNodeRequest;
import com.example.energier.server.model.request.UpdateGroupNodeRequest;
import com.example.energier.server.model.responce.GroupNodeResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.GroupMember;
import com.example.energier.server.persistence.GroupModule;
import com.example.energier.server.persistence.GroupNode;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.GroupMemberRepository;
import com.example.energier.server.repository.GroupNodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Group trees for every module: a group holds members (meters, compressors,
 * products…) and other groups, and a member can be in many groups.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class GroupNodeService {

    private final GroupNodeRepository nodeRepository;
    private final GroupMemberRepository memberRepository;
    private final CompanyRepository companyRepository;

    /** Every node of one module, flat; the client assembles the tree. */
    public List<GroupNodeResponse> list(Integer companyId, GroupModule module) {
        return nodeRepository.findAllByCompany_IdAndModuleOrderByIdAsc(companyId, module).stream()
                .map(this::toResponse)
                .toList();
    }

    public GroupNodeResponse create(Integer companyId, GroupModule module, CreateGroupNodeRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        GroupNode parent = request.getParentId() == null || request.getParentId() <= 0
                ? null
                : find(companyId, module, request.getParentId());

        GroupNode node = GroupNode.builder()
                .company(company)
                .module(module)
                .name(requireText(request.getName(), "Group name"))
                .description(trimToNull(request.getDescription()))
                .color(trimToNull(request.getColor()))
                .gasCoefficient(gasCoefficient(module, request.getGasCoefficient()))
                .parent(parent)
                .createdOn(Instant.now())
                .build();

        return toResponse(nodeRepository.save(node));
    }

    public GroupNodeResponse update(Integer companyId, GroupModule module, Integer id, UpdateGroupNodeRequest request) {
        GroupNode node = find(companyId, module, id);

        if (request.getName() != null) node.setName(requireText(request.getName(), "Group name"));
        if (request.getDescription() != null) node.setDescription(trimToNull(request.getDescription()));
        if (request.getColor() != null) node.setColor(trimToNull(request.getColor()));
        if (request.getGasCoefficient() != null) {
            node.setGasCoefficient(gasCoefficient(module, request.getGasCoefficient()));
        }
        if (request.getParentId() != null) {
            if (request.getParentId() == 0) {
                node.setParent(null);
            } else {
                if (request.getParentId().equals(id)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A group cannot be its own parent");
                }
                GroupNode parent = find(companyId, module, request.getParentId());
                assertNotDescendant(id, parent);
                assertSubtreeMembersNotInAncestors(node, parent);
                node.setParent(parent);
            }
        }

        return toResponse(nodeRepository.save(node));
    }

    public GroupNodeResponse setArchived(Integer companyId, GroupModule module, Integer id, boolean archived) {
        GroupNode node = find(companyId, module, id);
        node.setArchived(archived);
        return toResponse(nodeRepository.save(node));
    }

    /**
     * Deletes a group. Its sub-groups are re-parented to its own parent (so no
     * subtree is lost) and its memberships are removed. Members themselves are
     * never deleted.
     */
    public void delete(Integer companyId, GroupModule module, Integer id) {
        GroupNode node = find(companyId, module, id);

        for (GroupNode child : nodeRepository.findAllByParent_Id(id)) {
            assertSubtreeMembersNotInAncestors(child, node.getParent());
            child.setParent(node.getParent());
            nodeRepository.save(child);
        }
        memberRepository.deleteAllByGroup_Id(id);
        nodeRepository.delete(node);
    }

    /** Adds a member to a group. Idempotent: adding twice is a no-op. */
    public GroupNodeResponse attach(Integer companyId, GroupModule module, Integer id, Integer memberId) {
        GroupNode node = find(companyId, module, id);
        if (memberId == null || memberId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "memberId is required");
        }
        if (memberRepository.findByGroup_IdAndMemberId(id, memberId).isEmpty()) {
            assertMemberNotInRelatedGroup(node, memberId);
            memberRepository.save(GroupMember.builder()
                    .group(node)
                    .memberId(memberId)
                    .createdOn(Instant.now())
                    .build());
        }
        return toResponse(node);
    }

    public GroupNodeResponse detach(Integer companyId, GroupModule module, Integer id, Integer memberId) {
        GroupNode node = find(companyId, module, id);
        memberRepository.findByGroup_IdAndMemberId(id, memberId)
                .ifPresent(memberRepository::delete);
        return toResponse(node);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /**
     * A member can live in many groups, but not twice along one branch: if the
     * group or one of its ancestors/subgroups already contains it, adding it
     * would duplicate it in the same subtree.
     */
    private void assertMemberNotInRelatedGroup(GroupNode node, Integer memberId) {
        GroupNode ancestor = node.getParent();
        int guard = 0;
        while (ancestor != null && guard++ < 100) {
            if (memberRepository.findByGroup_IdAndMemberId(ancestor.getId(), memberId).isPresent()) {
                throw memberConflict(node.getModule(), memberId, ancestor, "parent");
            }
            ancestor = ancestor.getParent();
        }

        for (GroupNode descendant : descendants(node.getId())) {
            if (memberRepository.findByGroup_IdAndMemberId(descendant.getId(), memberId).isPresent()) {
                throw memberConflict(node.getModule(), memberId, descendant, "subgroup");
            }
        }
    }

    /**
     * When a group is moved (or a deleted group's children are re-parented),
     * none of the subtree's members may already exist on the new ancestor chain.
     */
    private void assertSubtreeMembersNotInAncestors(GroupNode node, GroupNode newParent) {
        if (newParent == null) return;

        Set<Integer> subtreeMembers = new HashSet<>(memberIdsOf(node));
        for (GroupNode descendant : descendants(node.getId())) {
            subtreeMembers.addAll(memberIdsOf(descendant));
        }
        if (subtreeMembers.isEmpty()) return;

        GroupNode cursor = newParent;
        int guard = 0;
        while (cursor != null && guard++ < 100) {
            Set<Integer> ancestorMembers = memberIdsOf(cursor);
            for (Integer memberId : subtreeMembers) {
                if (ancestorMembers.contains(memberId)) {
                    throw memberConflict(node.getModule(), memberId, cursor, "parent");
                }
            }
            cursor = cursor.getParent();
        }
    }

    private Set<Integer> memberIdsOf(GroupNode group) {
        Set<Integer> ids = new HashSet<>();
        for (GroupMember member : memberRepository.findAllByGroup_Id(group.getId())) {
            ids.add(member.getMemberId());
        }
        return ids;
    }

    private List<GroupNode> descendants(Integer groupId) {
        List<GroupNode> result = new ArrayList<>();
        Deque<Integer> queue = new ArrayDeque<>();
        queue.add(groupId);
        int guard = 0;
        while (!queue.isEmpty() && guard++ < 1000) {
            for (GroupNode child : nodeRepository.findAllByParent_Id(queue.poll())) {
                result.add(child);
                queue.add(child.getId());
            }
        }
        return result;
    }

    private ResponseStatusException memberConflict(
            GroupModule module,
            Integer memberId,
            GroupNode otherGroup,
            String relation
    ) {
        String label = switch (module) {
            case ELECTRIC -> "Electric meter";
            case WATER -> "Water meter";
            case GAS -> "Gas meter";
            case PRODUCTION -> "Product";
            case COMPRESSOR -> "Compressor";
        };
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                label + " " + memberId + " is already in the " + relation + " group \""
                        + otherGroup.getName() + "\". A member cannot be in both a group and its "
                        + relation + "."
        );
    }

    private GroupNode find(Integer companyId, GroupModule module, Integer id) {
        return nodeRepository.findByIdAndCompany_IdAndModule(id, companyId, module)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Group with id " + id + " not found"));
    }

    /** Walks up from {@code candidate}; rejects if {@code id} is one of its ancestors. */
    private void assertNotDescendant(Integer id, GroupNode candidate) {
        GroupNode cursor = candidate;
        int guard = 0;
        while (cursor != null) {
            if (cursor.getId().equals(id)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Cannot move a group inside its own sub-group");
            }
            cursor = cursor.getParent();
            if (++guard > 100) break;
        }
    }

    private Double gasCoefficient(GroupModule module, Double coefficient) {
        if (module != GroupModule.GAS) {
            if (coefficient != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "gasCoefficient is supported only for GAS groups");
            }
            return null;
        }
        if (coefficient == null) return 1.0;
        if (!Double.isFinite(coefficient) || coefficient <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gas group coefficient must be finite and greater than zero");
        }
        return coefficient;
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private GroupNodeResponse toResponse(GroupNode node) {
        return GroupNodeResponse.builder()
                .id(node.getId())
                .module(node.getModule().name())
                .name(node.getName())
                .description(node.getDescription())
                .color(node.getColor())
                .energyCalculationEnabled(node.getModule() == GroupModule.ELECTRIC
                        && Boolean.TRUE.equals(node.getEnergyCalculationEnabled()))
                .gasCoefficient(node.getModule() == GroupModule.GAS
                        ? gasCoefficient(GroupModule.GAS, node.getGasCoefficient()) : null)
                .parentId(node.getParent() != null ? node.getParent().getId() : null)
                .archived(Boolean.TRUE.equals(node.getArchived()))
                .createdOn(node.getCreatedOn().atZone(ZoneId.systemDefault()).toLocalDate().toString())
                .memberIds(memberRepository.findAllByGroup_Id(node.getId()).stream()
                        .map(GroupMember::getMemberId)
                        .toList())
                .build();
    }
}
