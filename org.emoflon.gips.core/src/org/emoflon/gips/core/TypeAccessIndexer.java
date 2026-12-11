package org.emoflon.gips.core;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;

/**
 * Class that holds the index for one specific node type.
 */
public class TypeAccessIndexer {

	/**
	 * If false, the indexer was not initialized before (e.g., by another parallel
	 * call).
	 */
	private boolean initialized = false;

	/**
	 * Map that holds the indexing information i.e., it maps a neighbor (`EObject`)
	 * to a set of node `EObject`s.
	 */
	private final Map<EObject, Set<EObject>> neighbor2node = Collections.synchronizedMap(new LinkedHashMap<>());

	/**
	 * TODO: not really sure if this field is actually needed
	 */
//	private TypeIndexer typeIndexer;

	/**
	 * Terminates the indexer instances. This method clears all lookup data
	 * structures and sets the initialization flag to `false`.
	 */
	public void terminate() {
		neighbor2node.clear();
		initialized = false;
	}

	private Set<EObject> getNodesOfNeighborSafe(final EObject neighbor) {
		Objects.requireNonNull(neighbor);
		final Set<EObject> query = Collections.synchronizedSet(new LinkedHashSet<>());
		query.addAll(getNodesOfNeighborUnsafe(neighbor));
		return query;
	}

	private Set<EObject> getNodesOfNeighborUnsafe(final EObject neighbor) {
		Objects.requireNonNull(neighbor);
		final Set<EObject> candidates = neighbor2node.get(neighbor);
		if (candidates != null) {
			return candidates;
		}
		return Collections.synchronizedSet(new LinkedHashSet<>());
	}

	public Set<EObject> getNodesOfNeighbors(final Set<EObject> neighbors) {
		Objects.requireNonNull(neighbors);

		// Find smallest set of nodes
		EObject candidateNeighbor = null;
		int candidateSize = Integer.MAX_VALUE;
		for (final EObject neighbor : neighbors) {
			// If a neighbor is not contained at all, return an empty collection
			// immediately. In this case, all other calculations can be skipped since the
			// final intersection will be empty.
			if (!neighbor2node.containsKey(neighbor)) {
				return Collections.synchronizedSet(new LinkedHashSet<>());
			}

			final int size = neighbor2node.get(neighbor).size();
			// First neighbor must be added as candidate regardless of its set size
			if (candidateNeighbor == null) {
				candidateNeighbor = neighbor;
				candidateSize = size;
			} else {
				// If the current neighbor has a smaller size than the previously found
				// candidate neighbor, replace it
				if (candidateSize > size) {
					candidateNeighbor = neighbor;
					candidateSize = size;
				}
			}
		}

		// Start with smallest set of neighbors
		final Set<EObject> query = getNodesOfNeighborSafe(candidateNeighbor);
		for (final EObject neighbor : neighbors) {
			// Skip candidate node
			if (!neighbor.equals(candidateNeighbor)) {
				query.retainAll(getNodesOfNeighborUnsafe(neighbor));
			}
		}

		return query;
	}

	private void putNode(final EObject neighbor, final EObject node) {
		Objects.requireNonNull(neighbor);
		Objects.requireNonNull(node);
		if (!neighbor2node.containsKey(neighbor)) {
			neighbor2node.put(neighbor, Collections.synchronizedSet(new LinkedHashSet<>()));
		}
		neighbor2node.get(neighbor).add(node);
	}

	public synchronized void initIfNecessary(final EClass nodeType, final TypeIndexer typeIndexer) {
		Objects.requireNonNull(nodeType);
		Objects.requireNonNull(typeIndexer);
		if (initialized)
			return;

		// TODO: not sure if the field is actually required
//		this.typeIndexer = typeIndexer;

//		final Collection<String> neighborNames = getTypeRefNodeNames(nodeType);
//
//		typeIndexer.getObjectsOfType(nodeType).stream() //
////				.map(node -> (EObject) node) //
//				.forEach(node -> {
//					for (final String neighborName : neighborNames) {
//						final EStructuralFeature feature = nodeType.getEStructuralFeature(neighborName);
//						final EObject neighbor = (EObject) node.eGet(feature);
//						this.putNode(neighbor, node);
//					}
//				});
		final List<EReference> refs = nodeType.getEAllReferences().stream().filter(r -> !r.isMany()).toList();
		typeIndexer.getObjectsOfType(nodeType).forEach(node -> {
			for (final EReference ref : refs) {
				if (node.eGet(ref) instanceof EObject neighbor) {
					putNode(neighbor, node);
				}
			}
		});

		initialized = true;
	}

	/**
	 * Finds all references with multiplicity `n..m` with `m=1` for a given type.
	 * 
	 * @param type EClass to find type references node names for.
	 * @return Collection of node names according to the aforementioned criteria.
	 */
	private Collection<String> getTypeRefNodeNames(final EClass type) {
		final Collection<String> allNodeNames = new HashSet<>();
		type.getEReferences().forEach(eref -> {
			// We only cache references with `0..1` multiplicity
			if (!eref.isMany()) {
				allNodeNames.add(eref.getName());
			}
		});
		return allNodeNames;
	}

}
