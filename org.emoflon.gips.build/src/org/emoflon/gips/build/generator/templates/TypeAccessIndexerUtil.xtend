package org.emoflon.gips.build.generator.templates

import java.util.LinkedList
import java.util.List
import org.eclipse.emf.ecore.EClass
import org.eclipse.emf.ecore.EObject
import org.eclipse.emf.ecore.EReference
import org.emoflon.gips.intermediate.GipsIntermediate.AttributeExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanBinaryExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanBinaryOperator
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanUnaryExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanUnaryOperator
import org.emoflon.gips.intermediate.GipsIntermediate.ContextReference
import org.emoflon.gips.intermediate.GipsIntermediate.GipsIntermediatePackage
import org.emoflon.gips.intermediate.GipsIntermediate.MemberReference
import org.emoflon.gips.intermediate.GipsIntermediate.NodeExpression
import org.emoflon.gips.intermediate.GipsIntermediate.RelationalExpression
import org.emoflon.gips.intermediate.GipsIntermediate.RelationalOperator
import org.emoflon.gips.intermediate.GipsIntermediate.SetFilter
import org.emoflon.gips.intermediate.GipsIntermediate.SetOperation

class TypeAccessIndexerUtil {

	/**
	 * Walks the leading chain of filter operations (joins are transformed into filters) and returns
	 * the context side of every conjunctive equality `element.ref == <context expression>` that can be
	 * answered by the TypeAccessIndexer. Stops at the first non-filter operation, since after e.g. a
	 * type select or a transformation, `element` is no longer an instance of `type`.
	 *
	 * @param contextIsEObject true if a plain `context` is a model object (type constraints/functions)
	 */
	static def List<ContextReference> findIndexableContextSides(SetOperation operation, EClass type,
		boolean contextIsEObject) {
		val results = new LinkedList<ContextReference>
		var current = operation
		while(current instanceof SetFilter) {
			val filter = current as SetFilter
			collect(filter.expression, type, contextIsEObject, results)
			current = filter.next
		}
		return results
	}

	private static def void collect(EObject expr, EClass type, boolean contextIsEObject,
		List<ContextReference> results) {
		if(expr instanceof BooleanBinaryExpression) {
			// Only conjunctions: each conjunct alone restricts the candidate set
			if(expr.operator == BooleanBinaryOperator.AND) {
				collect(expr.lhs, type, contextIsEObject, results)
				collect(expr.rhs, type, contextIsEObject, results)
			}
		} else if(expr instanceof BooleanUnaryExpression) {
			if(expr.operator == BooleanUnaryOperator.BRACKET)
				collect(expr.operand, type, contextIsEObject, results)
		} else if(expr instanceof RelationalExpression) {
			if(expr.operator == RelationalOperator.EQUAL) {
				if(isElementNeighborAccess(expr.lhs, type) && isContextObjectAccess(expr.rhs, contextIsEObject))
					results.add(expr.rhs as ContextReference)
				else if(isElementNeighborAccess(expr.rhs, type) && isContextObjectAccess(expr.lhs, contextIsEObject))
					results.add(expr.lhs as ContextReference)
			}
		}
	}

	/** `element.ref`, where `ref` is a single-valued EReference of `type` (or a super type),
	 *  i.e., exactly what the TypeAccessIndexer stores as a neighbor. */
	private static def boolean isElementNeighborAccess(EObject obj, EClass type) {
		if(!(obj instanceof MemberReference))
			return false
		val ref = obj as MemberReference
		if(ref.local || ref.setExpression !== null)
			return false
		val member = ref.member
		if(!(member instanceof AttributeExpression) || member.next !== null)
			return false
		val feature = (member as AttributeExpression).feature
		return feature instanceof EReference && !feature.many && type.EAllReferences.contains(feature)
	}

	/** A local expression evaluating to exactly one EObject:
	 *  `context`, `context.nodes.x`, `context.ref`, `context.nodes.x.ref`, ... */
	private static def boolean isContextObjectAccess(EObject obj, boolean contextIsEObject) {
		if(!(obj instanceof ContextReference))
			return false
		val ref = obj as ContextReference
		if(!ref.local || ref.setExpression !== null)
			return false

		// plain `context` (note: `ref.class == ContextReference` would never match, the runtime class is *Impl)
		if(ref.eClass === GipsIntermediatePackage.Literals.CONTEXT_REFERENCE)
			return contextIsEObject

		if(!(ref instanceof MemberReference))
			return false // e.g., VariableReference

		var member = (ref as MemberReference).member
		while(member !== null) {
			if(member instanceof AttributeExpression) {
				val feature = (member as AttributeExpression).feature
				if(!(feature instanceof EReference) || feature.many)
					return false
			} else if(!(member instanceof NodeExpression)) {
				return false
			}
			member = member.next
		}
		return true
	}
}