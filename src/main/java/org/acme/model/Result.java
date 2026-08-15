package org.acme.model;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Functional sealed Result monad representing either a Success with a value of type T or a Failure
 * with an error of type E.
 */
public sealed interface Result<T, E> permits Result.Success, Result.Failure {

    record Success<T, E>(T value) implements Result<T, E> {}

    record Failure<T, E>(E error) implements Result<T, E> {}

    static <T, E> Result<T, E> success(T value) {
        return new Success<>(value);
    }

    static <T, E> Result<T, E> failure(E error) {
        return new Failure<>(error);
    }

    default boolean isSuccess() {
        return this instanceof Success;
    }

    default boolean isFailure() {
        return this instanceof Failure;
    }

    default Result<T, E> onSuccess(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action cannot be null");
        if (this instanceof Success<T, E>(var value)) {
            action.accept(value);
        }
        return this;
    }

    default Result<T, E> onFailure(Consumer<? super E> action) {
        Objects.requireNonNull(action, "action cannot be null");
        if (this instanceof Failure<T, E>(var error)) {
            action.accept(error);
        }
        return this;
    }

    default <U> Result<U, E> map(Function<? super T, ? extends U> mapper) {
        Objects.requireNonNull(mapper, "mapper cannot be null");
        if (this instanceof Success<T, E>(var value)) {
            return Result.success(mapper.apply(value));
        }
        @SuppressWarnings("unchecked")
        Result<U, E> failure = (Result<U, E>) this;
        return failure;
    }

    default <F> Result<T, F> mapError(Function<? super E, ? extends F> mapper) {
        Objects.requireNonNull(mapper, "mapper cannot be null");
        if (this instanceof Failure<T, E>(var error)) {
            return Result.failure(mapper.apply(error));
        }
        @SuppressWarnings("unchecked")
        Result<T, F> success = (Result<T, F>) this;
        return success;
    }

    default T orElse(T fallback) {
        if (this instanceof Success<T, E>(var value)) {
            return value;
        }
        return fallback;
    }
}
