package org.emoflon.gips.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.EStructuralFeature;

/**
 * Index for one specific node type. For every requested reference path (e.g.,
 * "shift.room"), it maps the object at the end of the path to all nodes of the
 * type that reach it via this path. Path indices are built lazily on first use.
 *
 * The result of a query is a superset of the correct result. The generated code
 * always applies the original filter afterwards.
 */
public class TypeAccessIndexer {

	/**
	 * A single lookup key: the path (reference names separated by '.') starting at
	 * the node type and the object that must be found at its end.
	 */
	public record Key(String path, EObject value) {
		public Key {
			Objects.requireNonNull(path);
		}
	}

	private final EClass nodeType;
	private final TypeIndexer typeIndexer;

	/**
	 * path -> (object at the end of the path -> nodes). Inner maps are built
	 * completely inside computeIfAbsent and are read-only afterwards.
	 */
	private final Map<String, Map<EObject, Set<EObject>>> path2index = new ConcurrentHashMap<>();

	public TypeAccessIndexer(final EClass nodeType, final TypeIndexer typeIndexer) {
		this.nodeType = Objects.requireNonNull(nodeType);
		this.typeIndexer = Objects.requireNonNull(typeIndexer);
	}

	public void terminate() {
		path2index.clear();
	}

	/**
	 * Returns all nodes that fulfill every given key. Keys with a `null` value
	 * cannot be answered by the index and are ignored (the trailing filter handles
	 * them). If no usable key remains, all objects of the type are returned.
	 */
	public Set<EObject> getNodes(final Collection<Key> keys) {
		Objects.requireNonNull(keys);

		final List<Set<EObject>> candidates = new ArrayList<>(keys.size());
		for (final Key key : keys) {
			if (key.value() == null)
				continue;

			final Set<EObject> nodes = getIndex(key.path()).get(key.value());
			// Nothing reaches this object via this path -> the intersection is empty
			if (nodes == null)
				return Collections.synchronizedSet(new LinkedHashSet<>());

			candidates.add(nodes);
		}

		if (candidates.isEmpty())
			return typeIndexer.getObjectsOfType(nodeType);

		// Start with the smallest set, intersect with the others
		candidates.sort(Comparator.comparingInt(Set::size));
		final Set<EObject> result = Collections.synchronizedSet(new LinkedHashSet<>(candidates.get(0)));
		for (int i = 1; i < candidates.size(); i++) {
			result.retainAll(candidates.get(i));
		}
		return result;
	}

	private Map<EObject, Set<EObject>> getIndex(final String path) {
		// Parallel callers asking for the same path wait for a single build
		return path2index.computeIfAbsent(path, this::buildIndex);
	}

	private Map<EObject, Set<EObject>> buildIndex(final String path) {
		final List<EReference> references = resolvePath(path);
		final Map<EObject, Set<EObject>> index = new HashMap<>();

		for (final EObject node : typeIndexer.getObjectsOfType(nodeType)) {
			final EObject target = navigate(node, references);
			// Unset references along the path: the node cannot be found via this path
			if (target != null) {
				index.computeIfAbsent(target, k -> new HashSet<>()).add(node);
			}
		}

		return index;
	}

	private List<EReference> resolvePath(final String path) {
		final List<EReference> references = new ArrayList<>();
		EClass currentType = nodeType;
		for (final String name : path.split("\\.")) {
			final EStructuralFeature feature = currentType.getEStructuralFeature(name);
			if (!(feature instanceof EReference reference) || reference.isMany()) {
				throw new IllegalArgumentException("Path '" + path + "' of type '" + nodeType.getName()
						+ "' is not a chain of single-valued references (at '" + name + "').");
			}
			references.add(reference);
			currentType = reference.getEReferenceType();
		}
		return references;
	}

	private static EObject navigate(final EObject node, final List<EReference> references) {
		EObject current = node;
		for (final EReference reference : references) {
			if (current == null)
				return null;
			current = (EObject) current.eGet(reference);
		}
		return current;
	}
}
